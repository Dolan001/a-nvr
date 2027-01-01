import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart' show ScrollCacheExtent;
import 'package:flutter/services.dart';

import 'camera_recording_settings_screen.dart';
import 'camera_recordings_screen.dart';
import 'camera_setup_screen.dart';
import 'camera_snapshots_screen.dart';

typedef CameraHomeEntry = ({
  String cameraId,
  String name,
  bool enabled,
  bool archived,
  bool archiveCleanupPending,
  String mode,
  bool videoEnabled,
  bool imageEnabled,
  int? imageInterval,
});

/// Home opens on live tiles; List remains a static, saved user choice.
class CameraHomeScreen extends StatefulWidget {
  const CameraHomeScreen({
    super.key,
    required this.diagnosticsBuilder,
    required this.themeMode,
    required this.onThemeModeChanged,
  });

  final WidgetBuilder diagnosticsBuilder;
  final ThemeMode themeMode;
  final Future<bool> Function(ThemeMode) onThemeModeChanged;

  @override
  State<CameraHomeScreen> createState() => _CameraHomeScreenState();
}

class _CameraHomeScreenState extends State<CameraHomeScreen>
    with WidgetsBindingObserver {
  static const _channel = MethodChannel('a_nvr/phase0');
  List<CameraHomeEntry> _cameras = [];
  final Map<String, String> _states = {};
  final Map<String, bool> _active = {};
  final Map<String, bool> _concurrentPreview = {};
  final Map<String, int> _verifiedClips = {};
  final Map<String, int> _reconnectGaps = {};
  String _layout = 'HOME_GRID';
  String? _expandedCameraId;
  String _message = '';
  bool _loading = true;
  bool _statusPending = true;
  bool _themeSaving = false;
  bool _visible = true;
  int _tab = 0;
  int _generation = 0;
  int _layoutGeneration = 0;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _loadLayout();
    _reload();
  }

  @override
  void dispose() {
    _generation++;
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final visible = state == AppLifecycleState.resumed;
    if (mounted) setState(() => _visible = visible);
    if (visible) _reload();
  }

  Future<void> _loadLayout() async {
    final generation = _layoutGeneration;
    try {
      final layout = await _channel.invokeMethod<String>('getHomeLayout');
      if (!mounted || generation != _layoutGeneration) return;
      setState(
        () => _layout = layout == 'HOME_LIST' ? 'HOME_LIST' : 'HOME_GRID',
      );
    } catch (_) {
      // The owner-selected first-launch choice remains Live Grid.
    }
  }

  Future<void> _setLayout(String layout) async {
    if (layout == _layout) return;
    final generation = ++_layoutGeneration;
    try {
      await _channel.invokeMethod<String>('setHomeLayout', {'layout': layout});
      if (!mounted || generation != _layoutGeneration) return;
      setState(() {
        _layout = layout;
        if (layout == 'HOME_LIST') _expandedCameraId = null;
      });
    } catch (_) {
      if (mounted && generation == _layoutGeneration) {
        setState(() => _message = 'Home layout could not be saved.');
      }
    }
  }

  Future<void> _reload() async {
    final generation = ++_generation;
    if (mounted) {
      setState(() {
        _statusPending = true;
        _states.clear();
        _active.clear();
        _concurrentPreview.clear();
        _verifiedClips.clear();
        _reconnectGaps.clear();
      });
    }
    try {
      final rows = await _channel.invokeMethod<List<dynamic>>(
        'listSavedCameras',
      );
      if (!mounted || generation != _generation) return;
      final cameras = (rows ?? [])
          .whereType<Map>()
          .where((row) => row['cameraId'] is String && row['name'] is String)
          .map<CameraHomeEntry>(
            (row) => (
              cameraId: row['cameraId'] as String,
              name: row['name'] as String,
              enabled: row['enabled'] is bool ? row['enabled'] as bool : true,
              archived: row['archived'] == true,
              archiveCleanupPending: row['archiveCleanupPending'] == true,
              mode: row['mode'] is String
                  ? row['mode'] as String
                  : 'CONTINUOUS',
              videoEnabled: row['videoEnabled'] is bool
                  ? row['videoEnabled'] as bool
                  : true,
              imageEnabled: row['imageEnabled'] is bool
                  ? row['imageEnabled'] as bool
                  : false,
              imageInterval: row['snapshotIntervalSeconds'] is int
                  ? row['snapshotIntervalSeconds'] as int
                  : null,
            ),
          )
          .toList();
      setState(() {
        _cameras = cameras;
        if (!cameras.any(
          (camera) => camera.cameraId == _expandedCameraId && !camera.archived,
        )) {
          _expandedCameraId = null;
        }
        _loading = false;
      });
      await Future.wait(
        cameras
            .where((camera) => !camera.archived)
            .map((camera) => _refreshStatus(camera.cameraId, generation)),
      );
      if (mounted && generation == _generation) {
        setState(() => _statusPending = false);
      }
    } catch (_) {
      if (mounted && generation == _generation) {
        setState(() {
          _loading = false;
          _statusPending = false;
          _message = 'Saved camera list is unavailable.';
        });
      }
    }
  }

  Future<void> _refreshStatus(String cameraId, int generation) async {
    try {
      final status = await _channel
          .invokeMethod<Map<dynamic, dynamic>>('getContinuousStatus', {
            'cameraId': cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted ||
          generation != _generation ||
          !_cameras.any((camera) => camera.cameraId == cameraId)) {
        return;
      }
      setState(() {
        _states[cameraId] = status?['state'] is String
            ? status!['state'] as String
            : 'UNAVAILABLE';
        _active[cameraId] = status?['active'] == true;
        _concurrentPreview[cameraId] =
            status?['concurrentPreviewVerified'] == true;
        final clips = status?['readySegments'];
        final gaps = status?['reconnectGaps'];
        if (clips is int && clips >= 0) _verifiedClips[cameraId] = clips;
        if (gaps is int && gaps >= 0) _reconnectGaps[cameraId] = gaps;
      });
    } catch (_) {
      if (mounted && generation == _generation) {
        setState(() {
          _states[cameraId] = 'UNAVAILABLE';
          _active[cameraId] = false;
          _concurrentPreview.remove(cameraId);
          _verifiedClips.remove(cameraId);
          _reconnectGaps.remove(cameraId);
        });
      }
    }
  }

  Future<void> _record(CameraHomeEntry camera, bool start) async {
    setState(() => _visible = false);
    try {
      await _channel.invokeMethod<String>(
        start ? 'startContinuousRecording' : 'stopContinuousRecording',
        {'cameraId': camera.cameraId},
      );
      if (mounted) {
        setState(
          () => _message = start
              ? '${camera.name}: capture start accepted.'
              : '${camera.name}: Stop accepted; refresh after finalization.',
        );
      }
    } on PlatformException catch (error) {
      if (mounted) setState(() => _message = '${camera.name}: ${error.code}.');
    } catch (_) {
      if (mounted) {
        setState(() => _message = '${camera.name}: action unavailable.');
      }
    } finally {
      if (mounted) {
        setState(() => _visible = true);
        _reload();
      }
    }
  }

  Future<void> _deleteArchivedMedia(CameraHomeEntry camera) async {
    final approved = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: Text('Delete ${camera.name} retained media?'),
        content: const Text(
          'A-NVR will permanently delete eligible unpinned recordings and images '
          'for this archived camera. Pinned, in-use, incomplete, and unknown files '
          'stay on the phone. You can repeat cleanup after reviewing what remains.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('Delete eligible media'),
          ),
        ],
      ),
    );
    if (approved != true || !mounted) return;
    try {
      final started = await _channel
          .invokeMethod<Map<dynamic, dynamic>>(
            'deleteArchivedCameraEligibleMedia',
            {'cameraId': camera.cameraId, 'confirmed': true},
          )
          .timeout(const Duration(seconds: 8));
      final operationId = started?['operationId'];
      if (operationId is! String) {
        throw const FormatException('Cleanup operation is unavailable.');
      }
      Map<dynamic, dynamic>? summary;
      for (var attempt = 0; attempt < 30 && mounted; attempt++) {
        summary = await _channel
            .invokeMethod<Map<dynamic, dynamic>>(
              'getArchivedMediaCleanupStatus',
              {'cameraId': camera.cameraId, 'operationId': operationId},
            )
            .timeout(const Duration(seconds: 8));
        if (!{'PENDING', 'RUNNING'}.contains(summary?['state'])) break;
        await Future<void>.delayed(const Duration(seconds: 1));
      }
      if (!mounted) return;
      if ({'PENDING', 'RUNNING'}.contains(summary?['state'])) {
        setState(
          () => _message =
              '${camera.name}: cleanup is still running. Reopen this action to check progress.',
        );
        return;
      }
      final video = summary?['deletedVideo'];
      final images = summary?['deletedImages'];
      final remainingVideo = summary?['remainingVideo'];
      final remainingImages = summary?['remainingImages'];
      final remainingFiles = summary?['remainingFiles'];
      final unknownFiles = summary?['unknownFiles'];
      final state = summary?['state'];
      if (video is! int ||
          images is! int ||
          remainingVideo is! int ||
          remainingImages is! int ||
          remainingFiles is! int ||
          unknownFiles is! int ||
          state is! String) {
        throw const FormatException('Invalid cleanup status.');
      }
      setState(
        () => _message =
            '${camera.name}: deleted $video recordings and $images images. '
            '$remainingVideo video records and $remainingImages image records remain. '
            '$remainingFiles private files remain, including $unknownFiles unknown files. '
            'Cleanup state: $state.',
      );
      _reload();
    } catch (_) {
      if (mounted) {
        setState(
          () => _message =
              '${camera.name}: eligible media cleanup could not finish. '
              'Review the camera library before retrying.',
        );
      }
    }
  }

  Future<void> _openLive(CameraHomeEntry camera) async {
    setState(() => _visible = false);
    try {
      await _channel.invokeMethod<String>('startSavedCameraLive', {
        'cameraId': camera.cameraId,
      });
    } on PlatformException catch (error) {
      if (mounted) setState(() => _message = '${camera.name}: ${error.code}.');
    } catch (_) {
      if (mounted) {
        setState(() => _message = '${camera.name}: live view unavailable.');
      }
    } finally {
      if (mounted) setState(() => _visible = true);
    }
  }

  Future<void> _openPage(Widget page) async {
    setState(() => _visible = false);
    await Navigator.of(
      context,
    ).push(MaterialPageRoute<void>(builder: (_) => page));
    if (!mounted) return;
    setState(() => _visible = true);
    _reload();
  }

  bool get _recordingActive => _active.values.any((active) => active);
  bool get _previewBlocked =>
      _statusPending ||
      _recordingActive ||
      _states.values.any((state) => state == 'UNAVAILABLE');

  Color _stateColor(BuildContext context, CameraHomeEntry camera) {
    final scheme = Theme.of(context).colorScheme;
    if (camera.archived) return scheme.outline;
    if (!camera.enabled) return scheme.outline;
    if (_active[camera.cameraId] == true) return scheme.primary;
    final state = _states[camera.cameraId];
    if (state == 'UNAVAILABLE' || state == 'INTERRUPTED') return scheme.error;
    return scheme.onSurfaceVariant;
  }

  Widget _stateBadge(CameraHomeEntry camera) {
    final color = _stateColor(context, camera);
    final state = camera.archived
        ? 'ARCHIVED'
        : _states[camera.cameraId] ?? 'Loading';
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(100),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(
            _active[camera.cameraId] == true
                ? Icons.fiber_manual_record
                : Icons.circle_outlined,
            size: 12,
            color: color,
          ),
          const SizedBox(width: 6),
          Text(
            'Recorder: $state',
            style: Theme.of(
              context,
            ).textTheme.labelMedium?.copyWith(color: color),
          ),
        ],
      ),
    );
  }

  Widget _cameraActions(CameraHomeEntry camera) => Wrap(
    spacing: 4,
    children: [
      if (!camera.archived)
        TextButton(
          onPressed: camera.enabled && !_previewBlocked
              ? () => _openLive(camera)
              : null,
          child: const Text('Live'),
        ),
      TextButton(
        onPressed: () => _openPage(
          CameraRecordingsScreen(
            cameraId: camera.cameraId,
            cameraName: camera.name,
          ),
        ),
        child: const Text('Recordings'),
      ),
      TextButton(
        onPressed: () => _openPage(
          CameraSnapshotsScreen(
            cameraId: camera.cameraId,
            cameraName: camera.name,
          ),
        ),
        child: const Text('Images'),
      ),
      if (camera.archived)
        TextButton(
          onPressed: () => _deleteArchivedMedia(camera),
          child: const Text('Delete eligible media'),
        ),
      if (!camera.archived)
        TextButton(
          onPressed: () => _openPage(
            CameraRecordingSettingsScreen(
              cameraId: camera.cameraId,
              cameraName: camera.name,
            ),
          ),
          child: const Text('Settings'),
        ),
      if (!camera.archived)
        TextButton(
          onPressed: () => _openPage(
            CameraSetupScreen(
              cameraId: camera.cameraId,
              cameraName: camera.name,
              enabled: camera.enabled,
            ),
          ),
          child: const Text('Setup'),
        ),
      if (camera.archived)
        const SizedBox.shrink()
      else if (_active[camera.cameraId] == true)
        TextButton(
          onPressed: () => _record(camera, false),
          child: const Text('Stop'),
        )
      else
        TextButton(
          onPressed:
              camera.enabled &&
                  !_previewBlocked &&
                  camera.mode == 'CONTINUOUS' &&
                  (camera.videoEnabled ||
                      (camera.imageEnabled && camera.imageInterval != null))
              ? () => _record(camera, true)
              : null,
          child: const Text('Start'),
        ),
    ],
  );

  Widget _list() => ListView.builder(
    padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
    itemCount: _cameras.length + 1,
    itemBuilder: (context, index) {
      if (index == 0) {
        return Padding(
          padding: const EdgeInsets.fromLTRB(4, 4, 4, 14),
          child: Row(
            children: [
              Text(
                'Your cameras',
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const Spacer(),
              Text(
                '${_cameras.length} saved',
                style: Theme.of(context).textTheme.labelLarge?.copyWith(
                  color: Theme.of(context).colorScheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        );
      }
      final camera = _cameras[index - 1];
      return Padding(
        padding: const EdgeInsets.only(bottom: 12),
        child: Card(
          key: ValueKey('camera-${camera.cameraId}'),
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    CircleAvatar(
                      backgroundColor: Theme.of(
                        context,
                      ).colorScheme.primaryContainer,
                      foregroundColor: Theme.of(
                        context,
                      ).colorScheme.onPrimaryContainer,
                      child: const Icon(Icons.videocam_outlined),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            camera.name,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.titleMedium,
                          ),
                          Text(
                            camera.archived
                                ? 'Archived · media retained'
                                : camera.enabled
                                ? 'Enabled'
                                : 'Disabled',
                            style: Theme.of(context).textTheme.bodySmall,
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),
                _stateBadge(camera),
                const SizedBox(height: 10),
                if (camera.archiveCleanupPending)
                  Text(
                    'Credential cleanup pending; reopen A-NVR to retry.',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                if (!camera.archived)
                  Text(
                    'Capture: ${camera.mode}  ·  '
                    'Video ${camera.videoEnabled ? 'on' : 'off'}  ·  '
                    'Images ${camera.imageEnabled ? 'on' : 'off'}',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: Theme.of(context).colorScheme.onSurfaceVariant,
                    ),
                  ),
                if (_verifiedClips[camera.cameraId] case final int clips)
                  Padding(
                    padding: const EdgeInsets.only(top: 6),
                    child: Text(
                      '$clips verified video ${clips == 1 ? 'clip' : 'clips'}',
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ),
                if ((_reconnectGaps[camera.cameraId] ?? 0) > 0)
                  Padding(
                    padding: const EdgeInsets.only(top: 4),
                    child: Text(
                      '${_reconnectGaps[camera.cameraId]} reconnect '
                      '${_reconnectGaps[camera.cameraId] == 1 ? 'gap' : 'gaps'} '
                      'in latest session',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: Theme.of(context).colorScheme.error,
                      ),
                    ),
                  ),
                const Divider(height: 24),
                _cameraActions(camera),
              ],
            ),
          ),
        ),
      );
    },
  );

  Widget _gridActions(CameraHomeEntry camera) => Row(
    children: [
      TextButton(
        onPressed: camera.enabled && !_previewBlocked
            ? () => _openLive(camera)
            : null,
        child: const Text('Open live'),
      ),
      const Spacer(),
      PopupMenuButton<String>(
        tooltip: '${camera.name} actions',
        onSelected: (action) {
          switch (action) {
            case 'recordings':
              _openPage(
                CameraRecordingsScreen(
                  cameraId: camera.cameraId,
                  cameraName: camera.name,
                ),
              );
            case 'images':
              _openPage(
                CameraSnapshotsScreen(
                  cameraId: camera.cameraId,
                  cameraName: camera.name,
                ),
              );
            case 'settings':
              _openPage(
                CameraRecordingSettingsScreen(
                  cameraId: camera.cameraId,
                  cameraName: camera.name,
                ),
              );
            case 'setup':
              _openPage(
                CameraSetupScreen(
                  cameraId: camera.cameraId,
                  cameraName: camera.name,
                  enabled: camera.enabled,
                ),
              );
            case 'start':
              _record(camera, true);
            case 'stop':
              _record(camera, false);
          }
        },
        itemBuilder: (_) => [
          const PopupMenuItem(value: 'recordings', child: Text('Recordings')),
          const PopupMenuItem(value: 'images', child: Text('Images')),
          const PopupMenuItem(value: 'settings', child: Text('Settings')),
          const PopupMenuItem(value: 'setup', child: Text('Setup')),
          if (_active[camera.cameraId] == true)
            const PopupMenuItem(value: 'stop', child: Text('Stop'))
          else if (camera.enabled &&
              !_previewBlocked &&
              camera.mode == 'CONTINUOUS' &&
              (camera.videoEnabled ||
                  (camera.imageEnabled && camera.imageInterval != null)))
            const PopupMenuItem(value: 'start', child: Text('Start')),
        ],
      ),
    ],
  );

  Widget _grid() => LayoutBuilder(
    builder: (context, constraints) {
      final activeCameras = _cameras
          .where((camera) => !camera.archived)
          .toList();
      final visibleCameras = _expandedCameraId == null
          ? activeCameras
          : activeCameras
                .where((camera) => camera.cameraId == _expandedCameraId)
                .toList();
      if (visibleCameras.isEmpty) {
        return const Center(
          child: Text(
            'No active cameras. Open Camera List to browse archived media.',
          ),
        );
      }
      final columns = visibleCameras.length >= 2 && constraints.maxWidth >= 360
          ? 2
          : 1;
      return GridView.builder(
        scrollCacheExtent: const ScrollCacheExtent.pixels(0),
        itemCount: visibleCameras.length,
        gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: columns,
          mainAxisExtent: constraints.maxHeight.isFinite
              ? constraints.maxHeight.clamp(280.0, 520.0).toDouble()
              : 400,
        ),
        itemBuilder: (context, index) {
          final camera = visibleCameras[index];
          final recordingPreview =
              _active[camera.cameraId] == true &&
              {
                'WRITING_UNVERIFIED',
                'RECORDING',
              }.contains(_states[camera.cameraId]) &&
              _concurrentPreview[camera.cameraId] == true;
          final canPreview =
              index < 2 &&
              camera.enabled &&
              !_statusPending &&
              _visible &&
              (!_previewBlocked || recordingPreview);
          return Card(
            key: ValueKey('grid-${camera.cameraId}'),
            child: Column(
              children: [
                Expanded(
                  child: canPreview
                      ? AndroidView(
                          key: ValueKey('live-${camera.cameraId}'),
                          viewType: 'a_nvr/live_tile',
                          creationParams: {'cameraId': camera.cameraId},
                          creationParamsCodec: const StandardMessageCodec(),
                        )
                      : Center(
                          child: Text(
                            _statusPending
                                ? 'Checking recorder status'
                                : _recordingActive
                                ? 'Preview paused for recording'
                                : camera.enabled
                                ? 'Preview paused'
                                : 'Camera disabled',
                          ),
                        ),
                ),
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        camera.name,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                    IconButton(
                      tooltip: _expandedCameraId == camera.cameraId
                          ? 'Show all cameras'
                          : 'Expand ${camera.name} live tile',
                      onPressed: () => setState(
                        () => _expandedCameraId =
                            _expandedCameraId == camera.cameraId
                            ? null
                            : camera.cameraId,
                      ),
                      icon: Icon(
                        _expandedCameraId == camera.cameraId
                            ? Icons.fullscreen_exit
                            : Icons.fullscreen,
                      ),
                    ),
                  ],
                ),
                Text(
                  'Recorder: ${_states[camera.cameraId] ?? 'Loading'}',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                _gridActions(camera),
              ],
            ),
          );
        },
      );
    },
  );

  Widget _cameraSelector({required bool images}) => _cameras.isEmpty
      ? const Center(child: Text('No saved cameras. Add a camera to begin.'))
      : ListView.builder(
          itemCount: _cameras.length,
          itemBuilder: (context, index) {
            final camera = _cameras[index];
            return ListTile(
              key: ValueKey('selector-${camera.cameraId}'),
              title: Text(camera.name),
              subtitle: Text(
                camera.archived
                    ? 'Archived media'
                    : 'Recorder: ${_states[camera.cameraId] ?? 'Loading'}',
              ),
              trailing: const Icon(Icons.chevron_right),
              onTap: () => _openPage(
                images
                    ? CameraSnapshotsScreen(
                        cameraId: camera.cameraId,
                        cameraName: camera.name,
                      )
                    : CameraRecordingsScreen(
                        cameraId: camera.cameraId,
                        cameraName: camera.name,
                      ),
              ),
            );
          },
        );

  Widget _settings() => ListView(
    children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(20, 20, 20, 8),
        child: Text(
          'Appearance',
          style: Theme.of(context).textTheme.titleMedium,
        ),
      ),
      Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
        child: SegmentedButton<ThemeMode>(
          segments: const [
            ButtonSegment(value: ThemeMode.system, label: Text('System')),
            ButtonSegment(value: ThemeMode.light, label: Text('Light')),
            ButtonSegment(value: ThemeMode.dark, label: Text('Dark')),
          ],
          selected: {widget.themeMode},
          onSelectionChanged: _themeSaving
              ? null
              : (selection) async {
                  setState(() => _themeSaving = true);
                  final saved = await widget.onThemeModeChanged(
                    selection.first,
                  );
                  if (!mounted) return;
                  setState(() {
                    _themeSaving = false;
                    _message = saved ? '' : 'Appearance could not be saved.';
                  });
                },
        ),
      ),
      if (_message.isNotEmpty)
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 20),
          child: Text(_message),
        ),
      const Divider(),
      ListTile(
        title: const Text('Add camera / diagnostics'),
        onTap: () => _openPage(widget.diagnosticsBuilder(context)),
      ),
      for (final camera in _cameras.where((camera) => !camera.archived)) ...[
        ListTile(
          title: Text('${camera.name} recording settings'),
          onTap: () => _openPage(
            CameraRecordingSettingsScreen(
              cameraId: camera.cameraId,
              cameraName: camera.name,
            ),
          ),
        ),
        ListTile(
          title: Text('${camera.name} setup'),
          onTap: () => _openPage(
            CameraSetupScreen(
              cameraId: camera.cameraId,
              cameraName: camera.name,
              enabled: camera.enabled,
            ),
          ),
        ),
      ],
    ],
  );

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(switch (_tab) {
        1 => 'Recordings',
        2 => 'Images',
        3 => 'Settings',
        _ => 'A-NVR',
      }),
      actions: _tab == 0
          ? [
              IconButton(
                tooltip: 'Refresh cameras',
                onPressed: _reload,
                icon: const Icon(Icons.refresh_rounded),
              ),
            ]
          : null,
    ),
    bottomNavigationBar: NavigationBar(
      selectedIndex: _tab,
      onDestinationSelected: (index) {
        setState(() {
          _tab = index;
          _visible = index == 0;
          _message = '';
        });
        _reload();
      },
      destinations: const [
        NavigationDestination(icon: Icon(Icons.home_outlined), label: 'Home'),
        NavigationDestination(
          icon: Icon(Icons.movie_outlined),
          label: 'Recordings',
        ),
        NavigationDestination(
          icon: Icon(Icons.image_outlined),
          label: 'Images',
        ),
        NavigationDestination(
          icon: Icon(Icons.settings_outlined),
          label: 'Settings',
        ),
      ],
    ),
    body: _loading
        ? const Center(child: CircularProgressIndicator())
        : _tab == 1
        ? _cameraSelector(images: false)
        : _tab == 2
        ? _cameraSelector(images: true)
        : _tab == 3
        ? _settings()
        : Column(
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
                child: SizedBox(
                  width: double.infinity,
                  child: SegmentedButton<String>(
                    segments: const [
                      ButtonSegment(
                        value: 'HOME_GRID',
                        label: Text('Live Grid'),
                      ),
                      ButtonSegment(
                        value: 'HOME_LIST',
                        label: Text('Camera List'),
                      ),
                    ],
                    selected: {_layout},
                    onSelectionChanged: (value) => _setLayout(value.first),
                  ),
                ),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: Align(
                  alignment: Alignment.centerLeft,
                  child: TextButton.icon(
                    onPressed: () =>
                        _openPage(widget.diagnosticsBuilder(context)),
                    icon: const Icon(Icons.add_circle_outline),
                    label: const Text('Add camera / diagnostics'),
                  ),
                ),
              ),
              if (_message.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 20,
                    vertical: 4,
                  ),
                  child: Align(
                    alignment: Alignment.centerLeft,
                    child: Text(
                      _message,
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ),
                ),
              Expanded(
                child: _cameras.isEmpty
                    ? const Center(
                        child: Text('No saved cameras. Add a camera to begin.'),
                      )
                    : _layout == 'HOME_GRID'
                    ? _grid()
                    : _list(),
              ),
            ],
          ),
  );
}

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Camera-scoped limits; edits are accepted only while native recording is stopped.
class CameraRecordingSettingsScreen extends StatefulWidget {
  const CameraRecordingSettingsScreen({
    super.key,
    required this.cameraId,
    required this.cameraName,
  });

  final String cameraId;
  final String cameraName;

  @override
  State<CameraRecordingSettingsScreen> createState() =>
      _CameraRecordingSettingsScreenState();
}

class _CameraRecordingSettingsScreenState
    extends State<CameraRecordingSettingsScreen> {
  static const _channel = MethodChannel('a_nvr/phase0');
  static const _gib = 1024 * 1024 * 1024;
  static final _quotaChoices = List<int>.generate(20, (index) => index + 1);
  static const _segmentChoices = [30, 60, 120, 300];
  static const _ageChoices = [0, 1, 3, 7, 14];
  static const _imageIntervalChoices = [0, 10, 30, 60, 300];

  int? _segmentSeconds;
  int? _quotaGiB;
  int _currentQuotaBytes = _gib;
  int _ageDays = 0;
  int _currentAgeDays = 0;
  int _imageIntervalSeconds = 0;
  int _availableBytes = 0;
  int _reserveBytes = 0;
  String _mode = 'CONTINUOUS';
  bool _videoEnabled = true;
  bool _imageEnabled = false;
  bool _busy = true;
  String _message = '';

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final raw = await _channel
          .invokeMethod<Map<dynamic, dynamic>>('getRecordingPolicy', {
            'cameraId': widget.cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted) return;
      final seconds = raw?['segmentSeconds'];
      final quota = raw?['quotaBytes'];
      final available = raw?['availableBytes'];
      final reserve = raw?['recommendedReserveBytes'];
      final age = raw?['retentionDays'];
      final mode = raw?['mode'] ?? 'CONTINUOUS';
      final imageInterval = raw?['snapshotIntervalSeconds'];
      final videoEnabled = raw?['videoEnabled'] ?? true;
      final imageEnabled = raw?['imageEnabled'] ?? false;
      if (seconds is! int ||
          !_segmentChoices.contains(seconds) ||
          quota is! int ||
          quota < _gib ||
          available is! int ||
          reserve is! int ||
          (age != null && (age is! int || !_ageChoices.contains(age))) ||
          mode is! String ||
          videoEnabled is! bool ||
          imageEnabled is! bool ||
          (imageInterval != null &&
              (imageInterval is! int ||
                  !_imageIntervalChoices.contains(imageInterval))) ||
          !const {'OFF', 'CONTINUOUS'}.contains(mode)) {
        throw const FormatException('Invalid policy response');
      }
      setState(() {
        _segmentSeconds = seconds;
        _quotaGiB = _quotaChoices.contains(quota ~/ _gib) ? quota ~/ _gib : 1;
        _currentQuotaBytes = quota;
        _ageDays = age is int ? age : 0;
        _currentAgeDays = _ageDays;
        _availableBytes = available;
        _reserveBytes = reserve;
        _mode = mode;
        _videoEnabled = videoEnabled;
        _imageEnabled = imageEnabled;
        _imageIntervalSeconds = imageInterval is int ? imageInterval : 0;
        _busy = false;
      });
    } catch (_) {
      if (mounted) {
        setState(() {
          _busy = false;
          _message = 'Recording settings are unavailable.';
        });
      }
    }
  }

  Future<void> _save() async {
    final seconds = _segmentSeconds;
    final quotaGiB = _quotaGiB;
    if (seconds == null || quotaGiB == null || _busy) return;
    final quotaBytes = quotaGiB * _gib;
    if (quotaBytes < _currentQuotaBytes) {
      final approved = await showDialog<bool>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          title: const Text('Reduce recording quota?'),
          content: const Text(
            'When recording next starts, A-NVR may remove the oldest '
            'unpinned, unused recordings to meet the lower quota.',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, false),
              child: const Text('Cancel'),
            ),
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, true),
              child: const Text('Reduce quota'),
            ),
          ],
        ),
      );
      if (approved != true || !mounted) return;
    }
    if (_ageDays != 0 && (_currentAgeDays == 0 || _ageDays < _currentAgeDays)) {
      final approved = await showDialog<bool>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          title: const Text('Enable shorter age retention?'),
          content: const Text(
            'When recording next starts, A-NVR may remove unpinned, unused '
            'recordings older than the selected age.',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, false),
              child: const Text('Cancel'),
            ),
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, true),
              child: const Text('Enable age retention'),
            ),
          ],
        ),
      );
      if (approved != true || !mounted) return;
    }
    setState(() {
      _busy = true;
      _message = 'Saving recording settings…';
    });
    try {
      await _channel
          .invokeMethod<String>('setRecordingPolicy', {
            'cameraId': widget.cameraId,
            'segmentSeconds': seconds,
            'quotaBytes': quotaBytes,
            'retentionDays': _ageDays,
            'mode': _mode,
            'snapshotIntervalSeconds': _imageIntervalSeconds,
            'videoEnabled': _videoEnabled,
            'imageEnabled': _imageEnabled,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted) return;
      setState(() {
        _currentQuotaBytes = quotaBytes;
        _currentAgeDays = _ageDays;
        _message = 'Recording settings saved. They apply on the next Start.';
      });
    } catch (_) {
      if (mounted) {
        setState(
          () => _message =
              'Settings could not be saved. Stop recording and check free space.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text('${widget.cameraName} recording settings')),
    body: Padding(
      padding: const EdgeInsets.all(16),
      child: ListView(
        children: [
          if (_busy && _segmentSeconds == null)
            const CircularProgressIndicator(),
          if (_segmentSeconds != null) ...[
            const Text('Capture mode for this camera'),
            DropdownButton<String>(
              value: _mode,
              items: const [
                DropdownMenuItem(value: 'OFF', child: Text('Off')),
                DropdownMenuItem(
                  value: 'CONTINUOUS',
                  child: Text('Continuous capture'),
                ),
              ],
              onChanged: _busy
                  ? null
                  : (value) => setState(() => _mode = value ?? _mode),
            ),
            const Text(
              'A local camera motion event was verified for the Imou test unit. '
              'Event-only recording is still unavailable until the native '
              'listener, clip storage, and playback are tested. It will never '
              'fall back to motion inferred from video.',
            ),
            SwitchListTile(
              title: const Text('Video'),
              subtitle: const Text('Save continuous video segments'),
              value: _videoEnabled,
              onChanged: _busy ? null : (value) => setState(() => _videoEnabled = value),
            ),
            SwitchListTile(
              title: const Text('Images'),
              subtitle: const Text('Save scheduled camera images; manual capture is separate'),
              value: _imageEnabled,
              onChanged: _busy ? null : (value) => setState(() => _imageEnabled = value),
            ),
            if (!_videoEnabled && (!_imageEnabled || _imageIntervalSeconds == 0))
              const Text('To start image-only capture, enable Images and choose an interval.'),
            const Text('Segment target (keyframe aligned)'),
            DropdownButton<int>(
              value: _segmentSeconds,
              items: _segmentChoices
                  .map(
                    (value) => DropdownMenuItem(
                      value: value,
                      child: Text('$value seconds'),
                    ),
                  )
                  .toList(),
              onChanged: _busy
                  ? null
                  : (value) => setState(() => _segmentSeconds = value),
            ),
            const Text('Scheduled image interval'),
            DropdownButton<int>(
              value: _imageIntervalSeconds,
              items: _imageIntervalChoices
                  .map(
                    (value) => DropdownMenuItem(
                      value: value,
                      child: Text(value == 0 ? 'Off' : 'Every $value seconds'),
                    ),
                  )
                  .toList(),
              onChanged: _busy || !_imageEnabled
                  ? null
                  : (value) =>
                        setState(() => _imageIntervalSeconds = value ?? 0),
            ),
            const Text(
              'A-NVR saves images while this camera is actively capturing. '
              'Missed intervals are skipped, not queued.',
            ),
            const Text('Rolling quota for this camera'),
            DropdownButton<int>(
              value: _quotaGiB,
              items: _quotaChoices
                  .map(
                    (value) => DropdownMenuItem(
                      value: value,
                      child: Text('$value GiB'),
                    ),
                  )
                  .toList(),
              onChanged: _busy
                  ? null
                  : (value) => setState(() => _quotaGiB = value),
            ),
            Text(
              'Free: ${_availableBytes ~/ _gib} GiB; '
              'recommended reserve: ${_reserveBytes ~/ _gib} GiB',
            ),
            const Text('Age retention for eligible recordings'),
            DropdownButton<int>(
              value: _ageDays,
              items: _ageChoices
                  .map(
                    (value) => DropdownMenuItem(
                      value: value,
                      child: Text(
                        value == 0
                            ? 'Off'
                            : value == 1
                            ? '1 day'
                            : '$value days',
                      ),
                    ),
                  )
                  .toList(),
              onChanged: _busy
                  ? null
                  : (value) => setState(() => _ageDays = value ?? 0),
            ),
            ElevatedButton(
              onPressed: _busy ? null : _save,
              child: const Text('Save recording settings'),
            ),
          ],
          if (_message.isNotEmpty) Text(_message),
        ],
      ),
    ),
  );
}

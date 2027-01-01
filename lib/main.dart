import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'camera_recordings_screen.dart';
import 'camera_recording_settings_screen.dart';
import 'camera_setup_screen.dart';
import 'camera_snapshots_screen.dart';
import 'camera_home_screen.dart';
import 'app_theme.dart';

void main() => runApp(const ANvrApp());

class ANvrApp extends StatefulWidget {
  const ANvrApp({super.key});

  @override
  State<ANvrApp> createState() => _ANvrAppState();
}

class _ANvrAppState extends State<ANvrApp> {
  static const _channel = MethodChannel('a_nvr/phase0');
  ThemeMode _themeMode = ThemeMode.system;
  int _themeGeneration = 0;

  @override
  void initState() {
    super.initState();
    _loadTheme();
  }

  Future<void> _loadTheme() async {
    final generation = _themeGeneration;
    try {
      final saved = await _channel.invokeMethod<String>('getThemeMode');
      if (mounted && generation == _themeGeneration) {
        setState(() => _themeMode = _decodeTheme(saved));
      }
    } catch (_) {
      // System remains the safe first-launch appearance.
    }
  }

  static ThemeMode _decodeTheme(String? value) => switch (value) {
    'LIGHT' => ThemeMode.light,
    'DARK' => ThemeMode.dark,
    _ => ThemeMode.system,
  };

  Future<bool> _setTheme(ThemeMode mode) async {
    ++_themeGeneration;
    final value = switch (mode) {
      ThemeMode.light => 'LIGHT',
      ThemeMode.dark => 'DARK',
      ThemeMode.system => 'SYSTEM',
    };
    try {
      final saved = await _channel.invokeMethod<String>(
        'setThemeMode', {'mode': value});
      if (saved != value || !mounted) return false;
      setState(() => _themeMode = mode);
      return true;
    } catch (_) {
      return false;
    }
  }

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'A-NVR',
    theme: ANvrTheme.light(),
    darkTheme: ANvrTheme.dark(),
    themeMode: _themeMode,
    home: CameraHomeScreen(
      diagnosticsBuilder: (_) => const FeasibilityScreen(),
      themeMode: _themeMode,
      onThemeModeChanged: _setTheme,
    ),
  );
}

class FeasibilityScreen extends StatefulWidget {
  const FeasibilityScreen({super.key});

  @override
  State<FeasibilityScreen> createState() => _FeasibilityScreenState();
}

class _FeasibilityScreenState extends State<FeasibilityScreen>
    with WidgetsBindingObserver {
  static const _channel = MethodChannel('a_nvr/phase0');
  late final Future<Map<String, Object?>?> _environment = _readEnvironment();
  final _host = TextEditingController();
  final _cameraName = TextEditingController(text: 'Imou Ranger 2');
  final _port = TextEditingController(text: '554');
  final _path = TextEditingController(
    text: '/cam/realmonitor?channel=1&subtype=0',
  );
  final _capacityPreviewPath = TextEditingController(
    text: '/cam/realmonitor?channel=1&subtype=1',
  );
  final _username = TextEditingController();
  final _password = TextEditingController();
  String _routeMode = 'WIFI_LAN';
  int _durationSeconds = 30;
  String _state = 'IDLE';
  String _testFeedback = '';
  String _refreshFeedback = '';
  String _clipProbeFeedback = '';
  String _decodeFeedback = '';
  String _playbackFeedback = '';
  String _liveFeedback = '';
  String _discoveryStatus = '';
  String _portProbeFeedback = '';
  String _eventProbeFeedback = '';
  String _standardOnvifFeedback = '';
  String _saveFeedback = '';
  List<
    ({
      String cameraId,
      String name,
      bool enabled,
      String mode,
      bool videoEnabled,
      bool imageEnabled,
      int? imageInterval,
    })
  >
  _savedCameras = [];
  final Map<String, String> _continuousStates = {};
  final Map<String, int> _readySegmentCounts = {};
  final Map<String, int> _contiguousRotationCounts = {};
  final Map<String, int> _sourceDiscontinuityCounts = {};
  final Map<String, int> _reconnectGapCounts = {};
  final Map<String, int> _largestBoundaryDeltaMs = {};
  final Map<String, String> _continuousFeedback = {};
  final Map<String, String> _snapshotFeedback = {};
  final Set<String> _snapshotPending = {};
  int _cameraListGeneration = 0;
  List<({String host, int port, String source})> _candidates = [];
  ({String host, int port, String source})? _selectedCandidate;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'phaseZeroStateChanged' && call.arguments is String) {
        _applyCaptureState(call.arguments as String);
      }
    });
    _refreshState();
    _loadSavedCameras();
  }

  Future<void> _loadSavedCameras() async {
    final generation = ++_cameraListGeneration;
    try {
      final rows = await _channel.invokeMethod<List<dynamic>>(
        'listSavedCameras',
      );
      if (!mounted || generation != _cameraListGeneration) return;
      setState(
        () => _savedCameras = (rows ?? [])
            .whereType<Map>()
            .where((row) => row['cameraId'] is String && row['name'] is String)
            .map(
              (row) => (
                cameraId: row['cameraId'] as String,
                name: row['name'] as String,
                enabled: row['enabled'] is bool ? row['enabled'] as bool : true,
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
            .toList(),
      );
      for (final camera in _savedCameras) {
        _refreshContinuousStatus(camera.cameraId);
      }
    } on PlatformException {
      if (mounted) {
        setState(() => _saveFeedback = 'Saved camera list unavailable.');
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() => _saveFeedback = 'Saved camera list unavailable.');
      }
    }
  }

  void _showRecorderMessage(String message) {
    if (!mounted) return;
    final messenger = ScaffoldMessenger.of(context);
    messenger.clearSnackBars();
    messenger.showSnackBar(
      SnackBar(content: Text(message), duration: const Duration(seconds: 5)),
    );
  }

  Future<void> _captureSavedSnapshot(String cameraId) async {
    if (_snapshotPending.contains(cameraId)) return;
    setState(() {
      _snapshotPending.add(cameraId);
      _snapshotFeedback[cameraId] = 'Requesting one camera image…';
    });
    try {
      final started = await _channel
          .invokeMethod<Map<dynamic, dynamic>>('captureSavedSnapshot', {
            'cameraId': cameraId,
          })
          .timeout(const Duration(seconds: 8));
      final imageId = started?['imageId'];
      if (imageId is! String) throw const FormatException('No image ID');
      for (var attempt = 0; attempt < 30; attempt++) {
        if (!mounted) return;
        await Future<void>.delayed(const Duration(seconds: 1));
        if (!mounted) return;
        final raw = await _channel
            .invokeMethod<Map<dynamic, dynamic>>('getSavedSnapshotStatus', {
              'cameraId': cameraId,
              'imageId': imageId,
            })
            .timeout(const Duration(seconds: 8));
        final state = raw?['state'];
        if (state == 'READY' || state == 'RECOVERED') {
          setState(
            () => _snapshotFeedback[cameraId] =
                'Camera image saved privately. Open this camera’s images.',
          );
          return;
        }
        if (state == 'QUARANTINED' || state == 'UNKNOWN') {
          setState(
            () => _snapshotFeedback[cameraId] =
                'Image capture failed; no image was marked healthy.',
          );
          return;
        }
      }
      if (mounted) {
        setState(
          () => _snapshotFeedback[cameraId] =
              'Image is still unverified. Refresh its gallery later.',
        );
      }
    } catch (_) {
      if (mounted) {
        setState(
          () => _snapshotFeedback[cameraId] =
              'Image capture could not start. Stop recording and check the camera route.',
        );
      }
    } finally {
      if (mounted) setState(() => _snapshotPending.remove(cameraId));
    }
  }

  Future<void> _refreshContinuousStatus(
    String cameraId, {
    bool announce = false,
  }) async {
    final generation = _cameraListGeneration;
    if (announce && mounted) {
      setState(
        () =>
            _continuousFeedback[cameraId] = 'Refreshing native recorder state…',
      );
    }
    try {
      final status = await _channel
          .invokeMethod<Map<dynamic, dynamic>>('getContinuousStatus', {
            'cameraId': cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted ||
          generation != _cameraListGeneration ||
          !_savedCameras.any((camera) => camera.cameraId == cameraId)) {
        return;
      }
      const allowed = {
        'IDLE',
        'CONNECTING',
        'WRITING_UNVERIFIED',
        'RECORDING',
        'IMAGE_ONLY',
        'RECONNECT_WAIT',
        'STOPPING',
        'STOPPED',
        'INTERRUPTED',
        'FAILED',
        'CAMERA_NOT_FOUND',
        'CAMERA_UNAVAILABLE',
        'CREDENTIAL_UNAVAILABLE',
        'INVALID_CAMERA_SETUP',
        'RECOVERY_REQUIRED',
        'SEGMENT_FAILED',
        'VALIDATION_FAILED',
        'UNSUPPORTED_CODEC',
        'NATIVE_UNAVAILABLE',
        'FINALIZE_FAILED',
        'DB_STATE_FAILED',
        'NO_WIFI_ROUTE',
        'STORAGE_LOW',
        'RTSP_OPEN_FAILED',
        'SHORT_CAPTURE',
        'SOURCE_INTERRUPTED',
        'SESSION_QUOTA_REACHED',
        'STORAGE_QUOTA_BLOCKED',
        'IMAGE_MONITOR_FAILED',
        'NO_AUTOMATIC_OUTPUT',
      };
      final reported = status?['state'];
      final count = status?['readySegments'];
      final rotations = status?['contiguousRotations'];
      final discontinuities = status?['sourceDiscontinuities'];
      final reconnectGaps = status?['reconnectGaps'];
      final boundaryDeltaUs = status?['largestBoundaryDeltaUs'];
      setState(() {
        _continuousStates[cameraId] =
            reported is String && allowed.contains(reported)
            ? reported
            : 'UNAVAILABLE';
        _readySegmentCounts[cameraId] = count is int && count >= 0 ? count : 0;
        _contiguousRotationCounts[cameraId] = rotations is int && rotations >= 0
            ? rotations
            : 0;
        _sourceDiscontinuityCounts[cameraId] =
            discontinuities is int && discontinuities >= 0
            ? discontinuities
            : 0;
        _reconnectGapCounts[cameraId] =
            reconnectGaps is int && reconnectGaps >= 0 ? reconnectGaps : 0;
        _largestBoundaryDeltaMs[cameraId] =
            boundaryDeltaUs is int && boundaryDeltaUs >= 0
            ? boundaryDeltaUs ~/ 1000
            : 0;
      });
      if (announce) {
        final message =
            'Native recorder: ${_continuousStates[cameraId]}; '
            'verified segments: ${_readySegmentCounts[cameraId]}.';
        setState(() => _continuousFeedback[cameraId] = message);
        _showRecorderMessage(message);
      }
    } on PlatformException {
      if (mounted) {
        setState(() {
          _continuousStates[cameraId] = 'UNAVAILABLE';
          if (announce) {
            _continuousFeedback[cameraId] = 'Recording status unavailable.';
          }
        });
      }
      if (announce) _showRecorderMessage('Recording status unavailable.');
    } on MissingPluginException {
      if (mounted) {
        setState(() {
          _continuousStates[cameraId] = 'UNAVAILABLE';
          if (announce) {
            _continuousFeedback[cameraId] = 'Recording status unavailable.';
          }
        });
      }
      if (announce) _showRecorderMessage('Recording status unavailable.');
    } on TimeoutException {
      if (mounted && announce) {
        setState(
          () => _continuousFeedback[cameraId] = 'Recording status timed out.',
        );
        _showRecorderMessage('Recording status timed out.');
      }
    }
  }

  Future<void> _startContinuous(String cameraId) async {
    setState(() => _continuousFeedback[cameraId] = 'Starting native recorder…');
    try {
      final outcome = await _channel.invokeMethod<String>(
        'startContinuousRecording',
        {'cameraId': cameraId},
      );
      if (!mounted) return;
      setState(
        () => _continuousFeedback[cameraId] = outcome == 'START_ACCEPTED'
            ? 'Start accepted. Refresh this camera’s state after its first completed segment.'
            : 'Start was not accepted.',
      );
      await _refreshContinuousStatus(cameraId);
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(
        () => _continuousFeedback[cameraId] = error.code == 'BUSY'
            ? 'Another camera operation is active.'
            : 'Native recorder could not start.',
      );
    } on MissingPluginException {
      if (mounted) {
        setState(() => _continuousFeedback[cameraId] = 'Recorder unavailable.');
      }
    }
  }

  Future<void> _stopContinuous(String cameraId) async {
    try {
      final outcome = await _channel.invokeMethod<String>(
        'stopContinuousRecording',
        {'cameraId': cameraId},
      );
      if (!mounted) return;
      setState(
        () => _continuousFeedback[cameraId] = outcome == 'STOP_ACCEPTED'
            ? 'Stop accepted. Refresh after finalization.'
            : 'No active recorder for this camera.',
      );
      await _refreshContinuousStatus(cameraId);
    } on PlatformException {
      if (mounted) {
        setState(() => _continuousFeedback[cameraId] = 'Stop failed.');
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() => _continuousFeedback[cameraId] = 'Stop unavailable.');
      }
    }
  }

  Future<void> _playNewestContinuous(String cameraId) async {
    setState(() => _continuousFeedback[cameraId] = 'Opening verified segment…');
    try {
      await _channel
          .invokeMethod<String>('playNewestContinuousSegment', {
            'cameraId': cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (mounted) {
        setState(
          () => _continuousFeedback[cameraId] =
              'Opening this camera’s newest verified segment on the phone.',
        );
        _showRecorderMessage('Opening verified segment on this phone.');
      }
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(
        () => _continuousFeedback[cameraId] = error.code == 'NO_READY_SEGMENT'
            ? 'No verified segment is available for this camera.'
            : 'Recording playback could not open.',
      );
      _showRecorderMessage(_continuousFeedback[cameraId]!);
    } on MissingPluginException {
      if (mounted) {
        setState(
          () => _continuousFeedback[cameraId] =
              'Recording playback is unavailable.',
        );
        _showRecorderMessage(_continuousFeedback[cameraId]!);
      }
    } on TimeoutException {
      if (mounted) {
        setState(
          () => _continuousFeedback[cameraId] = 'Recording playback timed out.',
        );
        _showRecorderMessage('Recording playback timed out.');
      }
    }
  }

  Future<void> _saveCamera() async {
    if (_username.text.trim().isEmpty || _password.text.isEmpty) {
      setState(
        () => _saveFeedback = 'Enter the camera device login before saving.',
      );
      return;
    }
    setState(() => _saveFeedback = 'Saving camera setup locally…');
    try {
      await _channel.invokeMethod<Map<dynamic, dynamic>>('saveCamera', {
        'name': _cameraName.text.trim(),
        'host': _host.text.trim(),
        'port': int.tryParse(_port.text.trim()) ?? 0,
        'path': _path.text.trim(),
        'username': _username.text,
        'password': _password.text,
      });
      _password.clear();
      if (!mounted) return;
      setState(
        () => _saveFeedback =
            'Camera setup saved locally. You can test live view or start recording below.',
      );
      await _loadSavedCameras();
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(
        () => _saveFeedback = error.code == 'INVALID_INPUT'
            ? 'Check the camera name, private address, RTSP path and device login.'
            : 'Camera setup could not be saved securely.',
      );
    } on MissingPluginException {
      if (mounted) {
        setState(() => _saveFeedback = 'Camera setup is unavailable.');
      }
    }
  }

  Future<void> _startSavedCameraTest(String cameraId) async {
    setState(() => _saveFeedback = 'Starting bounded saved-camera test…');
    try {
      final outcome = await _channel.invokeMethod<String>(
        'startSavedCameraTest',
        {'cameraId': cameraId, 'durationSeconds': _durationSeconds},
      );
      if (!mounted) return;
      setState(
        () => _saveFeedback = outcome == 'QUEUED'
            ? 'Saved-camera test accepted. Refresh the native result after the selected length.'
            : 'Saved-camera test was not accepted.',
      );
      await _refreshState();
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(
        () => _saveFeedback = switch (error.code) {
          'BUSY' => 'Finish the active camera test first.',
          'PERMISSION_DENIED' =>
            'Notification permission is required before capture.',
          _ => 'Saved-camera test could not start.',
        },
      );
    } on MissingPluginException {
      if (mounted) {
        setState(() => _saveFeedback = 'Saved-camera test is unavailable.');
      }
    }
  }

  Future<void> _startSavedCameraLive(String cameraId) async {
    setState(
      () => _continuousFeedback[cameraId] = 'Opening saved camera live view…',
    );
    try {
      await _channel
          .invokeMethod<String>('startSavedCameraLive', {'cameraId': cameraId})
          .timeout(const Duration(seconds: 8));
      if (mounted) {
        setState(
          () => _continuousFeedback[cameraId] =
              'Saved camera live view opened on this phone.',
        );
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _continuousFeedback[cameraId] = error.code == 'RECORDER_ACTIVE'
              ? 'Saved main-stream preview is paused while recording. Use the verified substream capacity test.'
              : 'Saved camera live view could not open.',
        );
      }
    } catch (_) {
      if (mounted) {
        setState(
          () => _continuousFeedback[cameraId] =
              'Saved camera live view is unavailable.',
        );
      }
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _refreshState();
      for (final camera in _savedCameras) {
        _refreshContinuousStatus(camera.cameraId);
      }
    }
  }

  void _applyCaptureState(String value) {
    if (!mounted) return;
    setState(() {
      _state = value;
      if (_saveFeedback.startsWith('Saved-camera test accepted.') &&
          _state == 'SAVED_CAMERA_UNAVAILABLE') {
        _saveFeedback =
            'Saved camera setup or device login is unavailable. Re-enter it on the phone.';
      }
      if (_testFeedback.isNotEmpty) {
        _testFeedback = _state == 'CONTAINER_METADATA_OK'
            ? 'Container metadata passed on this phone. The private clip still needs playback validation.'
            : _state == 'CONTAINER_PROBE_FAILED'
            ? 'A file was written, but the phone could not verify its video metadata.'
            : _state == 'RTSP_OPEN_FAILED'
            ? 'Could not open the RTSP stream. Check the selected camera, path, and camera device login.'
            : _state == 'STREAM_INFO_FAILED'
            ? 'RTSP opened, but video stream details were unavailable.'
            : _state == 'NO_VIDEO_PACKETS'
            ? 'RTSP opened, but no video packets were written.'
            : _state == 'SHORT_CAPTURE'
            ? 'The stream ended before the selected test had enough video. The partial file remains unverified.'
            : _state == 'FILE_LIMIT_REACHED'
            ? 'The 768 MiB test file limit was reached. The partial file remains unverified.'
            : _state == 'STORAGE_LOW'
            ? 'The test stopped to preserve at least 1 GiB of free space. The partial file remains unverified.'
            : _state == 'HOTSPOT_ROUTE_UNAVAILABLE'
            ? 'No unique local hotspot route was found for this camera. Check that the phone hotspot is on, mobile data is off, and the camera joined it.'
            : _state == 'SAVED_CAMERA_UNAVAILABLE'
            ? 'Saved camera setup or device login is unavailable. Re-enter it on the phone.'
            : _state == 'INTERRUPTED'
            ? 'The test was interrupted before a verified result. Its private partial file is not a completed recording; start a new test when ready.'
            : _state == 'QUEUED' ||
                  _state == 'CONNECTING' ||
                  _state == 'RUNNING_UNVERIFIED'
            ? 'Test request accepted. Capture state: $_state.'
            : 'Capture state: $_state. No recording is confirmed.';
      }
    });
  }

  Future<Map<String, Object?>?> _readEnvironment() async {
    try {
      return await _channel.invokeMapMethod<String, Object?>(
        'getPhaseZeroEnvironment',
      );
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  Future<void> _refreshState({bool showFeedback = false}) async {
    if (showFeedback && mounted) {
      setState(() => _refreshFeedback = 'Checking the native test state…');
    }
    try {
      final state = await _channel.invokeMethod<String>('getPhaseZeroState');
      final value = state ?? 'UNKNOWN';
      _applyCaptureState(value);
      if (showFeedback && mounted) {
        setState(() => _refreshFeedback = 'Latest native result: $value.');
      }
    } on PlatformException {
      if (mounted) {
        setState(() {
          _state = 'UNAVAILABLE';
          if (showFeedback) _refreshFeedback = 'Native result unavailable.';
        });
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() {
          _state = 'UNAVAILABLE';
          if (showFeedback) _refreshFeedback = 'Native result unavailable.';
        });
      }
    }
  }

  Future<void> _start() async {
    if (_username.text.isNotEmpty && _password.text.isEmpty) {
      setState(
        () => _testFeedback =
            'Enter the camera device password again. A-NVR clears it after each accepted test.',
      );
      return;
    }
    setState(() => _testFeedback = 'Sending test request…');
    final args = <String, Object?>{
      'host': _host.text.trim(),
      'port': int.tryParse(_port.text.trim()) ?? 0,
      'path': _path.text.trim(),
      'username': _username.text,
      'password': _password.text,
      'routeMode': _routeMode,
      'durationSeconds': _durationSeconds,
    };
    try {
      await _channel.invokeMethod<String>('startPhaseZero', args);
      _password.clear();
      if (mounted) {
        setState(
          () => _testFeedback =
              'Test request accepted. Tap Refresh test result to check capture.',
        );
      }
      await _refreshState();
    } on PlatformException catch (error) {
      if (mounted) {
        setState(() {
          _state = error.code;
          _testFeedback = switch (error.code) {
            'INVALID_INPUT' =>
              'Check the camera address, RTSP port, and path, then try again.',
            'BUSY' => 'A test is already running. Refresh its result.',
            'PERMISSION_DENIED' => 'Android notification permission is needed.',
            'FGS_NOT_ALLOWED' => 'Android blocked the capture service.',
            _ => 'Could not start test: ${error.code}.',
          };
        });
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() {
          _state = 'UNAVAILABLE';
          _testFeedback = 'Native capture is unavailable.';
        });
      }
    }
  }

  Future<void> _startLive({bool concurrentTest = false}) async {
    if (_username.text.isNotEmpty && _password.text.isEmpty) {
      setState(
        () => _liveFeedback =
            'Enter the camera device password again. A-NVR clears it after each accepted test.',
      );
      return;
    }
    setState(
      () => _liveFeedback = concurrentTest
          ? 'Opening bounded live/recording capacity test…'
          : 'Opening bounded live view test…',
    );
    try {
      await _channel
          .invokeMethod<String>('startPhaseZeroLive', <String, Object?>{
            'host': _host.text.trim(),
            'port': int.tryParse(_port.text.trim()) ?? 0,
            'path': concurrentTest
                ? _capacityPreviewPath.text.trim()
                : _path.text.trim(),
            'username': _username.text,
            'password': _password.text,
            'routeMode': _routeMode,
            'concurrentTest': concurrentTest,
          });
      _password.clear();
      if (mounted) {
        setState(
          () => _liveFeedback = concurrentTest
              ? 'Capacity test opened. Verify moving live video, then refresh the recording result after it ends.'
              : 'Live test opened. Confirm visible motion and camera identity on the native screen.',
        );
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _liveFeedback = switch (error.code) {
            'INVALID_INPUT' => 'Check the camera address, RTSP port and path.',
            'ROUTE_UNSUPPORTED' =>
              'This live test currently uses the existing Wi-Fi LAN.',
            'RECORDING_REQUIRED' =>
              'Start a bounded recording before the capacity test.',
            'RECORDER_ACTIVE' =>
              'Finish the recording test before opening live view.',
            'BUSY' => 'A live view test is already opening.',
            _ => 'Live view test could not open.',
          },
        );
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() => _liveFeedback = 'Live view test is unavailable.');
      }
    }
  }

  Future<void> _stop() async {
    try {
      await _channel.invokeMethod<String>('stopPhaseZero');
      await _refreshState();
    } on PlatformException catch (error) {
      if (mounted) setState(() => _state = error.code);
    }
  }

  Future<void> _probeExistingClip() async {
    setState(() => _clipProbeFeedback = 'Checking private clip on this phone…');
    try {
      final outcome = await _channel.invokeMethod<String>(
        'probeExistingPhaseZeroClip',
      );
      if (!mounted) return;
      setState(() {
        _clipProbeFeedback = switch (outcome) {
          'CONTAINER_METADATA_OK' =>
            'Newest private clip metadata passed on this phone. Playback remains unverified.',
          'CONTAINER_PROBE_FAILED' =>
            'The phone could not verify the newest private clip metadata.',
          'NO_PENDING_CLIP' => 'No private test clip was found.',
          _ => 'Clip check unavailable.',
        };
      });
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _clipProbeFeedback = error.code == 'BUSY'
              ? 'Wait for the active test to finish before checking its clip.'
              : 'Clip check unavailable.',
        );
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() => _clipProbeFeedback = 'Clip check unavailable.');
      }
    }
  }

  Future<void> _decodeNewestClip() async {
    setState(
      () => _decodeFeedback = 'Decoding the private clip on this phone…',
    );
    try {
      final outcome = await _channel.invokeMethod<String>(
        'decodeNewestPhaseZeroClip',
      );
      if (!mounted) return;
      setState(() {
        _decodeFeedback = switch (outcome) {
          'DECODE_OK' =>
            'Newest private clip decoded on this phone with at least 25 seconds of video. Visual playback and seeking remain unverified.',
          'DECODE_SHORT' =>
            'The clip decoded, but its video spans less than 25 seconds.',
          'DECODE_FAILED' =>
            'The phone could not decode the complete private clip.',
          'NO_PENDING_CLIP' => 'No private test clip was found.',
          _ => 'Clip decode check unavailable.',
        };
      });
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _decodeFeedback = error.code == 'BUSY'
              ? 'Wait for the active test or clip check to finish.'
              : 'Clip decode check unavailable.',
        );
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() => _decodeFeedback = 'Clip decode check unavailable.');
      }
    }
  }

  Future<void> _playNewestClip() async {
    try {
      await _channel.invokeMethod<String>('playNewestPhaseZeroClip');
      if (mounted) {
        setState(
          () => _playbackFeedback =
              'Private playback opened. Close it to return to this test screen.',
        );
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _playbackFeedback = switch (error.code) {
            'BUSY' => 'Finish the active test before playback.',
            'NO_PENDING_CLIP' =>
              'No metadata-verified test clip is available for the latest result.',
            _ => 'Private playback could not open.',
          },
        );
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() => _playbackFeedback = 'Private playback is unavailable.');
      }
    }
  }

  Future<void> _discoverImou() async {
    setState(() {
      _discoveryStatus = 'Looking for local cameras on Wi-Fi…';
      _candidates = [];
      _selectedCandidate = null;
    });
    try {
      final replies = await _channel.invokeListMethod<dynamic>(
        'discoverImouCandidates',
      );
      final candidates = <({String host, int port, String source})>[];
      for (final reply in replies ?? <dynamic>[]) {
        if (reply is Map && reply['host'] is String && reply['port'] is int) {
          final source = switch (reply['source']) {
            'ONVIF_REPLY' => 'ONVIF reply; RTSP port proposed',
            'RTSP_SERVICE' => 'RTSP service advertisement',
            'TCP_PORT' => 'Open TCP port only',
            _ => 'Discovery method unknown',
          };
          candidates.add((
            host: reply['host'] as String,
            port: reply['port'] as int,
            source: source,
          ));
        }
      }
      if (!mounted) return;
      if (candidates.isEmpty) {
        setState(
          () => _discoveryStatus =
              'No camera endpoint found on local RTSP ports. Check the router’s connected devices list.',
        );
        return;
      }
      setState(() {
        _candidates = candidates;
        _discoveryStatus =
            'Choose an endpoint, then confirm the camera before entering credentials.';
      });
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _discoveryStatus = switch (error.code) {
            'NO_WIFI' => 'Connect the phone to the camera Wi-Fi network first.',
            'PERMISSION_DENIED' => 'Local discovery permission is unavailable.',
            'BUSY' => 'A discovery probe is already running.',
            _ =>
              'Local discovery failed. Check the router’s connected devices list.',
          },
        );
      }
    } on MissingPluginException {
      if (mounted) setState(() => _discoveryStatus = 'Discovery unavailable');
    }
  }

  Future<void> _probeLocalRtspPorts() async {
    setState(() => _portProbeFeedback = 'Checking common local ports…');
    try {
      final outcome = await _channel.invokeMethod<String>(
        'probeLocalRtspPorts',
        <String, Object?>{'host': _host.text.trim()},
      );
      if (!mounted) return;
      setState(() {
        final reported = outcome?.startsWith('OPEN_PORTS:') == true
            ? outcome!.substring('OPEN_PORTS:'.length).split(',')
            : <String>[];
        final allowed = {'554', '8554', '10554', '80', '443', '8899', '8080'};
        _portProbeFeedback =
            reported.isNotEmpty &&
                reported.length <= allowed.length &&
                reported.every(allowed.contains) &&
                reported.toSet().length == reported.length
            ? 'Open local TCP ports: ${reported.join(', ')}. An open port does not prove RTSP or ONVIF.'
            : switch (outcome) {
                'TCP_554_OPEN' =>
                  'TCP port 554 is open on Wi-Fi. RTSP and camera identity are not yet verified.',
                'TCP_8554_OPEN' =>
                  'TCP port 8554 is open on Wi-Fi. RTSP and camera identity are not yet verified.',
                'TCP_10554_OPEN' =>
                  'TCP port 10554 is open on Wi-Fi. RTSP and camera identity are not yet verified.',
                'HOST_TCP_REACHABLE' =>
                  'The device answered a local web port, but no tested RTSP port answered.',
                'NO_TESTED_PORT_OPEN' =>
                  'None of the tested local ports answered. This does not prove RTSP is unsupported.',
                'NO_WIFI' =>
                  'Connect the S10e to the camera Wi-Fi network first.',
                _ => 'Local port check unavailable.',
              };
      });
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _portProbeFeedback = error.code == 'INVALID_INPUT'
              ? 'Enter the camera’s private LAN IPv4 address first.'
              : error.code == 'BUSY'
              ? 'A local port check is already active.'
              : 'Local port check unavailable.',
        );
      }
    } on MissingPluginException {
      if (mounted) {
        setState(() => _portProbeFeedback = 'Local port check unavailable.');
      }
    }
  }

  Future<void> _probeOnvifEventService() async {
    setState(
      () => _eventProbeFeedback = 'Checking ONVIF service advertisement…',
    );
    try {
      final outcome = await _channel.invokeMethod<String>(
        'probeOnvifEventService',
        <String, Object?>{'host': _host.text.trim()},
      );
      if (!mounted) return;
      setState(() {
        _eventProbeFeedback = switch (outcome) {
          'EVENT_SERVICE_ADVERTISED' =>
            'Camera advertises an ONVIF event service. Topics and actual camera events are not yet verified.',
          'EVENT_SERVICE_NOT_LISTED' =>
            'ONVIF device response did not list an event service. Other local event methods remain unknown.',
          'AUTH_REQUIRED' =>
            'ONVIF device service requires authentication. Event capability remains unknown.',
          'NO_ONVIF_REPLY' =>
            'The selected camera did not answer this ONVIF discovery check. Event capability remains unknown.',
          'ONVIF_REPLY_NO_SAFE_ENDPOINT' =>
            'The selected camera answered discovery but did not provide a usable same-camera device endpoint. Event capability remains unknown.',
          'ONVIF_REPLY_DIFFERENT_HOST' =>
            'The camera advertised a device address different from the selected endpoint. A-NVR did not contact it; event capability remains unknown.',
          'ONVIF_REPLY_HTTPS_ONLY' =>
            'The camera advertised only an HTTPS device endpoint. This diagnostic cannot verify it; event capability remains unknown.',
          'ONVIF_REPLY_NO_XADDR' =>
            'The camera answered discovery without a device-service address. Event capability remains unknown.',
          'ONVIF_REPLY_INVALID_XML' =>
            'The camera reply could not be parsed safely. Event capability remains unknown.',
          'NO_WIFI' => 'Connect the phone to the camera Wi-Fi network first.',
          _ => 'ONVIF event-service check was inconclusive.',
        };
      });
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _eventProbeFeedback = error.code == 'INVALID_INPUT'
              ? 'Enter the camera’s private LAN IPv4 address first.'
              : 'ONVIF event-service check was inconclusive.',
        );
      }
    } on MissingPluginException {
      if (mounted) {
        setState(
          () =>
              _eventProbeFeedback = 'ONVIF event-service check is unavailable.',
        );
      }
    }
  }

  Future<void> _probeStandardOnvifPath() async {
    setState(
      () =>
          _standardOnvifFeedback = 'Checking same-camera standard ONVIF path…',
    );
    try {
      final outcome = await _channel.invokeMethod<String>(
        'probeStandardOnvifPath',
        <String, Object?>{'host': _host.text.trim()},
      );
      if (!mounted) return;
      setState(() {
        _standardOnvifFeedback = switch (outcome) {
          'EVENT_SERVICE_ADVERTISED' =>
            'The standard ONVIF device path lists an event service. Actual topics and camera events remain unverified.',
          'EVENT_SERVICE_NOT_LISTED' =>
            'The standard ONVIF device path answered but did not list an event service. Other local event methods remain unknown.',
          'STANDARD_AUTH_REQUIRED' =>
            'The standard device path asked for authentication. ONVIF and event capability remain unverified.',
          'STANDARD_PATH_NOT_FOUND' =>
            'No ONVIF device service was found at the standard port-80 path. Other endpoints remain possible.',
          'STANDARD_NOT_ONVIF' =>
            'Port 80 answered, but the response was not a valid ONVIF device-service reply.',
          'STANDARD_PATH_UNAVAILABLE' =>
            'The standard port-80 ONVIF device path did not give a usable reply. Event capability remains unknown.',
          'STANDARD_TIMEOUT' =>
            'The standard port-80 ONVIF request timed out. Event capability remains unknown.',
          'STANDARD_TRANSPORT_FAILED' =>
            'The standard port-80 ONVIF connection failed after TCP reachability. Event capability remains unknown.',
          'STANDARD_HTTP_DISABLED' =>
            'Android blocked local HTTP for this build. Event capability remains unknown.',
          'STANDARD_REDIRECT_BLOCKED' =>
            'The standard ONVIF path redirected; A-NVR did not follow it. Event capability remains unknown.',
          'STANDARD_REQUEST_REJECTED' =>
            'Port 80 rejected this ONVIF GetServices request. Event capability remains unknown.',
          'STANDARD_SERVER_ERROR' =>
            'Port 80 returned a server error for ONVIF GetServices. Event capability remains unknown.',
          'PERMISSION_DENIED' =>
            'Android denied this local ONVIF request. Event capability remains unknown.',
          'NO_WIFI' => 'Connect the phone to the camera Wi-Fi network first.',
          _ => 'Standard ONVIF path check was inconclusive.',
        };
      });
    } on PlatformException catch (error) {
      if (!mounted) return;
      setState(
        () => _standardOnvifFeedback = error.code == 'INVALID_INPUT'
            ? 'Select a private camera address first.'
            : error.code == 'BUSY'
            ? 'Another ONVIF check is in progress.'
            : 'Standard ONVIF path check unavailable.',
      );
    } on MissingPluginException {
      if (mounted) {
        setState(
          () =>
              _standardOnvifFeedback = 'Standard ONVIF path check unavailable.',
        );
      }
    }
  }

  void _selectCandidate(({String host, int port, String source}) selected) {
    _host.text = selected.host;
    _port.text = selected.port.toString();
    _path.text = '/cam/realmonitor?channel=1&subtype=0';
    _capacityPreviewPath.text = '/cam/realmonitor?channel=1&subtype=1';
    _username.clear();
    _password.clear();
    setState(() {
      _selectedCandidate = selected;
      _discoveryStatus =
          'Endpoint filled. Confirm the camera identity and RTSP path before starting a test.';
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _channel.setMethodCallHandler(null);
    _host.dispose();
    _cameraName.dispose();
    _port.dispose();
    _path.dispose();
    _capacityPreviewPath.dispose();
    _username.dispose();
    _password.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('A-NVR')),
    body: SafeArea(
      child: ListView(
        padding: const EdgeInsets.all(24),
        children: [
          Text(
            'Phase 0: feasibility',
            style: Theme.of(context).textTheme.headlineSmall,
          ),
          const SizedBox(height: 16),
          const Text('Recording unverified'),
          const SizedBox(height: 8),
          const Text(
            'A bounded camera test writes a private .mkv.part file. '
            'The app does not yet validate or publish clips as recordings.',
          ),
          const SizedBox(height: 16),
          FutureBuilder<Map<String, Object?>?>(
            future: _environment,
            builder: (context, snapshot) => Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  snapshot.data?['androidApi'] is int
                      ? 'Android API ${snapshot.data!['androidApi']}'
                      : 'Android device information unavailable',
                ),
                Text(
                  snapshot.data?['ffmpegLoaded'] == true
                      ? 'Native writer libraries loaded'
                      : 'Native writer libraries unavailable',
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          Text('Capture state: $_state'),
          if (_state == 'INTERRUPTED')
            const Text(
              'Capture was interrupted. Any private .mkv.part file remains untrusted.',
            ),
          if (_state == 'RUNNING_UNVERIFIED')
            const Text(
              'Test in progress; no clip result yet. Motion alerts from other camera apps do not control this test.',
            ),
          TextButton(
            onPressed: () => _refreshState(showFeedback: true),
            child: const Text('Refresh state'),
          ),
          const SizedBox(height: 12),
          OutlinedButton(
            onPressed: _discoverImou,
            child: const Text('Find local camera endpoints'),
          ),
          if (_discoveryStatus.isNotEmpty) Text(_discoveryStatus),
          if (_candidates.isNotEmpty)
            Text(
              'Found ${_candidates.length} possible '
              '${_candidates.length == 1 ? 'endpoint' : 'endpoints'}.',
            ),
          for (var index = 0; index < _candidates.length; index++)
            ListTile(
              title: Text('Camera endpoint ${index + 1}'),
              subtitle: Text(
                '${_candidates[index].host}:${_candidates[index].port} · ${_candidates[index].source}; identity unverified',
              ),
              trailing: _selectedCandidate == _candidates[index]
                  ? const Icon(Icons.check)
                  : const Icon(Icons.chevron_right),
              onTap: () => _selectCandidate(_candidates[index]),
            ),
          const SizedBox(height: 8),
          TextField(
            controller: _cameraName,
            decoration: const InputDecoration(labelText: 'Camera name'),
          ),
          TextField(
            controller: _host,
            decoration: const InputDecoration(
              labelText: 'Camera LAN IPv4 address',
            ),
          ),
          TextButton(
            onPressed: _probeLocalRtspPorts,
            child: const Text('Check typed camera local ports'),
          ),
          if (_portProbeFeedback.isNotEmpty) Text(_portProbeFeedback),
          TextButton(
            onPressed: _probeOnvifEventService,
            child: const Text('Check camera ONVIF event service'),
          ),
          if (_eventProbeFeedback.isNotEmpty) Text(_eventProbeFeedback),
          TextButton(
            onPressed: _probeStandardOnvifPath,
            child: const Text('Check standard local ONVIF path'),
          ),
          if (_standardOnvifFeedback.isNotEmpty) Text(_standardOnvifFeedback),
          TextField(
            controller: _port,
            keyboardType: TextInputType.number,
            decoration: const InputDecoration(labelText: 'RTSP port'),
          ),
          TextField(
            controller: _path,
            decoration: const InputDecoration(
              labelText: 'RTSP path, beginning with /',
              helperText:
                  'Imou candidate path; check camera settings if it fails.',
            ),
          ),
          TextField(
            controller: _username,
            decoration: const InputDecoration(labelText: 'Camera username'),
          ),
          TextField(
            controller: _password,
            obscureText: true,
            enableSuggestions: false,
            autocorrect: false,
            decoration: const InputDecoration(
              labelText: 'Camera password',
              helperText:
                  'Re-enter after selecting an endpoint or starting a test.',
            ),
          ),
          OutlinedButton(
            onPressed: _saveCamera,
            child: const Text('Save camera setup securely'),
          ),
          if (_saveFeedback.isNotEmpty) Text(_saveFeedback),
          if (_savedCameras.isNotEmpty)
            Text(
              "Saved camera setups: ${_savedCameras.map((camera) => camera.enabled ? camera.name : "${camera.name} (disabled)").join(", ")}",
            ),
          for (final camera in _savedCameras)
            TextButton(
              onPressed: camera.enabled
                  ? () => _startSavedCameraTest(camera.cameraId)
                  : null,
              child: Text('Test saved ${camera.name} for selected length'),
            ),
          for (final camera in _savedCameras) ...[
            Text(
              '${camera.name} native recorder: '
              '${_continuousStates[camera.cameraId] ?? 'LOADING'}; '
              'verified segments: ${_readySegmentCounts[camera.cameraId] ?? 0}',
            ),
            Text(
              'Capture mode: ${switch (camera.mode) {
                'OFF' => 'Off',
                'CONTINUOUS' => camera.videoEnabled ? (camera.imageEnabled ? 'Video and images' : 'Continuous video') : (camera.imageEnabled ? 'Scheduled images' : 'No output'),
                _ => 'Unavailable',
              }}',
            ),
            Text(
              'Same-session rotations: '
              '${_contiguousRotationCounts[camera.cameraId] ?? 0}; '
              'source discontinuities: '
              '${_sourceDiscontinuityCounts[camera.cameraId] ?? 0}; '
              'reconnect gaps: ${_reconnectGapCounts[camera.cameraId] ?? 0}; '
              'largest source DTS step: '
              '${_largestBoundaryDeltaMs[camera.cameraId] ?? 0} ms',
            ),
            const Text(
              'Experimental continuous test: one RTSP session with '
              'keyframe-aligned segments, saved camera storage settings and '
              'explicit outage gaps. Long-run reliability needs device verification.',
            ),
            OutlinedButton(
              onPressed: camera.enabled
                  ? () => _startSavedCameraLive(camera.cameraId)
                  : null,
              child: Text('Live ${camera.name}'),
            ),
            OutlinedButton(
              onPressed:
                  camera.enabled && !_snapshotPending.contains(camera.cameraId)
                  ? () => _captureSavedSnapshot(camera.cameraId)
                  : null,
              child: Text('Capture one ${camera.name} image'),
            ),
            const Text('Manual image capture uses the saved camera stream.'),
            if (_snapshotFeedback[camera.cameraId]?.isNotEmpty == true)
              Text(_snapshotFeedback[camera.cameraId]!),
            TextButton(
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (_) => CameraSnapshotsScreen(
                    cameraId: camera.cameraId,
                    cameraName: camera.name,
                  ),
                ),
              ),
              child: Text('Browse ${camera.name} images'),
            ),
            OutlinedButton(
              onPressed:
                  camera.enabled &&
                      camera.mode == 'CONTINUOUS' &&
                      (camera.videoEnabled ||
                          (camera.imageEnabled && camera.imageInterval != null))
                  ? () => _startContinuous(camera.cameraId)
                  : null,
              child: Text('Start ${camera.name} capture'),
            ),
            OutlinedButton(
              onPressed: () => _stopContinuous(camera.cameraId),
              child: Text('Stop ${camera.name} continuous test'),
            ),
            TextButton(
              onPressed: () =>
                  _refreshContinuousStatus(camera.cameraId, announce: true),
              child: Text('Refresh ${camera.name} recorder state'),
            ),
            TextButton(
              onPressed: () => _playNewestContinuous(camera.cameraId),
              child: Text('Play newest verified ${camera.name} segment'),
            ),
            TextButton(
              onPressed: () async {
                final changed = await Navigator.of(context).push<bool>(
                  MaterialPageRoute<bool>(
                    builder: (_) => CameraSetupScreen(
                      cameraId: camera.cameraId,
                      cameraName: camera.name,
                      enabled: camera.enabled,
                    ),
                  ),
                );
                if (changed == true) _loadSavedCameras();
              },
              child: Text('${camera.name} setup'),
            ),
            TextButton(
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (_) => CameraRecordingsScreen(
                    cameraId: camera.cameraId,
                    cameraName: camera.name,
                  ),
                ),
              ),
              child: Text('Browse ${camera.name} recordings'),
            ),
            TextButton(
              onPressed: () async {
                await Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => CameraRecordingSettingsScreen(
                      cameraId: camera.cameraId,
                      cameraName: camera.name,
                    ),
                  ),
                );
                if (mounted) _loadSavedCameras();
              },
              child: Text('${camera.name} recording settings'),
            ),
            if (_continuousFeedback[camera.cameraId]?.isNotEmpty == true)
              Text(_continuousFeedback[camera.cameraId]!),
          ],
          DropdownButtonFormField<String>(
            initialValue: _routeMode,
            decoration: const InputDecoration(labelText: 'Test network route'),
            items: const [
              DropdownMenuItem(
                value: 'WIFI_LAN',
                child: Text('Existing Wi-Fi LAN'),
              ),
            ],
            onChanged: (value) {
              if (value != null) setState(() => _routeMode = value);
            },
          ),
          const SizedBox(height: 16),
          DropdownButtonFormField<int>(
            initialValue: _durationSeconds,
            decoration: const InputDecoration(
              labelText: 'Recording test length',
            ),
            items: const [
              DropdownMenuItem(value: 30, child: Text('30 seconds')),
              DropdownMenuItem(value: 300, child: Text('5 minutes')),
              DropdownMenuItem(value: 1800, child: Text('30 minutes')),
              DropdownMenuItem(value: 3600, child: Text('1 hour')),
            ],
            onChanged: (value) {
              if (value != null) setState(() => _durationSeconds = value);
            },
          ),
          const Text(
            'Private test file limit: 768 MiB; at least 1 GiB free space is reserved.',
          ),
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: _startLive,
            child: const Text('Test 60-second live view'),
          ),
          if (_state == 'RUNNING_UNVERIFIED') ...[
            TextField(
              controller: _capacityPreviewPath,
              decoration: const InputDecoration(
                labelText: 'Capacity preview RTSP path',
                helperText:
                    'Imou substream candidate; actual support is unverified.',
              ),
            ),
            OutlinedButton(
              onPressed: () => _startLive(concurrentTest: true),
              child: const Text('Test substream live view during recording'),
            ),
            const Text(
              'Capacity probe: opening a second camera session may interrupt this test recording. Re-enter the device password before opening live view; verify the recording result afterward.',
            ),
          ],
          if (_liveFeedback.isNotEmpty) Text(_liveFeedback),
          const SizedBox(height: 8),
          FilledButton(
            onPressed: _start,
            child: Text(
              'Start ${_durationSeconds == 30
                  ? '30-second'
                  : _durationSeconds == 300
                  ? '5-minute'
                  : _durationSeconds == 1800
                  ? '30-minute'
                  : '1-hour'} test',
            ),
          ),
          if (_testFeedback.isNotEmpty)
            Text(_testFeedback, key: const ValueKey('testFeedback')),
          TextButton(
            onPressed: () => _refreshState(showFeedback: true),
            child: const Text('Refresh test result'),
          ),
          if (_refreshFeedback.isNotEmpty) Text(_refreshFeedback),
          TextButton(
            onPressed: _probeExistingClip,
            child: const Text('Check newest private clip'),
          ),
          if (_clipProbeFeedback.isNotEmpty) Text(_clipProbeFeedback),
          TextButton(
            onPressed: _decodeNewestClip,
            child: const Text('Decode newest private clip on phone'),
          ),
          if (_decodeFeedback.isNotEmpty) Text(_decodeFeedback),
          TextButton(
            onPressed: _playNewestClip,
            child: const Text('Play metadata-verified test clip on phone'),
          ),
          if (_playbackFeedback.isNotEmpty) Text(_playbackFeedback),
          OutlinedButton(onPressed: _stop, child: const Text('Stop test')),
        ],
      ),
    ),
  );
}

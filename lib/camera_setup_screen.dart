import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Edits display metadata without changing a camera UUID or its media ownership.
class CameraSetupScreen extends StatefulWidget {
  const CameraSetupScreen({
    super.key,
    required this.cameraId,
    required this.cameraName,
    required this.enabled,
  });

  final String cameraId;
  final String cameraName;
  final bool enabled;

  @override
  State<CameraSetupScreen> createState() => _CameraSetupScreenState();
}

class _CameraSetupScreenState extends State<CameraSetupScreen>
    with WidgetsBindingObserver {
  static const _channel = MethodChannel('a_nvr/phase0');
  late final TextEditingController _name;
  final _host = TextEditingController();
  final _port = TextEditingController();
  final _path = TextEditingController();
  final _username = TextEditingController();
  final _password = TextEditingController();
  final _previewPath = TextEditingController();
  late bool _enabled;
  bool _busy = false;
  bool _connectionLoaded = false;
  String _message = '';
  String _capability = 'Stream capability: unknown until live view is tested.';
  String _previewState = 'Separate preview: unknown.';
  String _eventProbeState = 'Camera event service: unverified.';
  String _eventTopicsState = 'Camera event topics: unverified.';
  String _liveEventState = 'Live camera event transition: unverified.';

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _name = TextEditingController(text: widget.cameraName);
    _enabled = widget.enabled;
    _loadConnection();
    _loadCapability();
    _loadPreview(refreshPath: true);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _loadPreview(refreshPath: false);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _name.dispose();
    _host.dispose();
    _port.dispose();
    _path.dispose();
    _username.dispose();
    _password.dispose();
    _previewPath.dispose();
    super.dispose();
  }

  Future<void> _loadConnection() async {
    try {
      final raw = await _channel
          .invokeMethod<Map<dynamic, dynamic>>('getSavedCameraConnection', {
            'cameraId': widget.cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted ||
          raw == null ||
          raw['host'] is! String ||
          raw['port'] is! int ||
          raw['path'] is! String ||
          raw['username'] is! String) {
        return;
      }
      _host.text = raw['host'] as String;
      _port.text = '${raw['port']}';
      _path.text = raw['path'] as String;
      _username.text = raw['username'] as String;
      setState(() => _connectionLoaded = true);
    } catch (_) {
      if (mounted) setState(() => _message = 'Connection details unavailable.');
    }
  }

  Future<void> _loadCapability() async {
    try {
      final raw = await _channel
          .invokeMethod<Map<dynamic, dynamic>>('getSavedCameraCapability', {
            'cameraId': widget.cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted || raw?['status'] != 'VERIFIED_FIRST_FRAME') return;
      final codec = raw?['videoCodec'];
      final width = raw?['width'];
      final height = raw?['height'];
      if (codec is String && width is int && height is int) {
        setState(
          () => _capability =
              'Last verified live frame: $codec, $width × $height. '
              'Recheck after changing the camera connection.',
        );
      }
    } catch (_) {
      // No capability row is a normal state before a successful live preview.
    }
  }

  Future<void> _loadPreview({required bool refreshPath}) async {
    try {
      final raw = await _channel
          .invokeMethod<Map<dynamic, dynamic>>('getSavedPreviewPath', {
            'cameraId': widget.cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted) return;
      if (refreshPath) {
        _previewPath.text = raw?['saved'] == true
            ? ''
            : widget.cameraName == 'Imou Ranger 2'
            ? '/cam/realmonitor?channel=1&subtype=1'
            : '';
      }
      setState(
        () => _previewState = raw?['state'] == 'VERIFIED_CONCURRENT'
            ? 'Separate preview verified with recording.'
            : 'Separate preview unverified; Home pauses it during recording.',
      );
    } catch (_) {
      if (mounted) {
        setState(() => _previewState = 'Separate preview setup unavailable.');
      }
    }
  }

  Future<void> _savePreview() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await _channel
          .invokeMethod<String>('setSavedPreviewPath', {
            'cameraId': widget.cameraId,
            'path': _previewPath.text.trim(),
          })
          .timeout(const Duration(seconds: 8));
      if (mounted) {
        setState(
          () => _previewState =
              'Preview candidate saved. Start video recording, then verify it here.',
        );
      }
    } catch (_) {
      if (mounted) {
        setState(
          () => _previewState =
              'Preview path was not saved. Stop recording and use a separate RTSP path.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _testPreview() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await _channel
          .invokeMethod<String>('testSavedConcurrentPreview', {
            'cameraId': widget.cameraId,
          })
          .timeout(const Duration(seconds: 8));
      if (mounted) {
        setState(
          () => _previewState =
              'Visible preview check opened. Wait for a new saved video segment.',
        );
      }
    } catch (_) {
      if (mounted) {
        setState(
          () => _previewState =
              'Start this camera’s video recorder before verifying its preview.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _saveConnection() async {
    if (_busy || !_connectionLoaded) return;
    setState(() {
      _busy = true;
      _message = 'Saving camera connection…';
    });
    try {
      await _channel
          .invokeMethod<String>('updateSavedCameraConnection', {
            'cameraId': widget.cameraId,
            'host': _host.text.trim(),
            'port': int.tryParse(_port.text.trim()) ?? 0,
            'path': _path.text.trim(),
            'username': _username.text.trim(),
            'password': _password.text,
          })
          .timeout(const Duration(seconds: 8));
      if (mounted) {
        setState(() {
          _message =
              'Camera connection saved. Test live view before recording.';
          _capability = 'Stream capability: unknown until live view is tested.';
        });
      }
    } catch (_) {
      if (mounted) {
        setState(
          () => _message =
              'Connection could not be saved. Stop recording and check the fields.',
        );
      }
    } finally {
      _password.clear();
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _probeSavedEvents() async {
    if (_busy || !_connectionLoaded) return;
    setState(() {
      _busy = true;
      _eventProbeState = 'Checking saved camera’s local ONVIF service…';
    });
    try {
      final code = await _channel.invokeMethod<String>('probeSavedOnvifEvents', {
        'cameraId': widget.cameraId,
      }).timeout(const Duration(seconds: 12));
      if (!mounted) return;
      setState(() => _eventProbeState = switch (code) {
        'EVENT_SERVICE_ADVERTISED' =>
          'ONVIF event service advertised. Real event topics and transitions still need verification.',
        'EVENT_SERVICE_NOT_LISTED' =>
          'The authenticated ONVIF device reply listed no event service.',
        'EVENT_ENDPOINT_UNVERIFIED' =>
          'ONVIF listed Events, but its service address did not match this camera.',
        'AUTH_REJECTED' =>
          'The camera rejected the saved device login for ONVIF.',
        'AUTH_METHOD_UNAVAILABLE' =>
          'This ONVIF path requested an authentication method A-NVR cannot use yet.',
        'STANDARD_PATH_NOT_FOUND' =>
          'No ONVIF service at the standard port 80 path. A different local path may exist.',
        'NOT_ONVIF_REPLY' =>
          'Port 80 answered, but its reply was not an ONVIF device service.',
        'HTML_REPLY' =>
          'The camera returned a web page at the standard ONVIF path.',
        'SOAP_AUTH_FAULT' =>
          'The camera returned an ONVIF authentication fault; its ONVIF login may differ from RTSP.',
        'SOAP_ACTION_FAULT' =>
          'The camera recognized SOAP but rejected this ONVIF capability request.',
        'SOAP_OTHER_FAULT' || 'SOAP_UNEXPECTED_REPLY' =>
          'The camera answered SOAP, but the event service is still unverified.',
        'NO_WIFI' => 'Connect to the camera’s Wi-Fi network first.',
        'CAMERA_UNAVAILABLE' || 'LOGIN_UNAVAILABLE' =>
          'Saved camera connection or device login is unavailable.',
        'TIMEOUT' || 'TRANSPORT_FAILED' =>
          'The saved camera did not complete this local ONVIF check.',
        _ => 'ONVIF event capability remains unverified ($code).',
      });
    } catch (_) {
      if (mounted) {
        setState(() => _eventProbeState = 'Local ONVIF check unavailable.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _probeSavedEventTopics() async {
    if (_busy || !_connectionLoaded) return;
    setState(() {
      _busy = true;
      _eventTopicsState = 'Checking local camera event topics…';
    });
    try {
      final code = await _channel.invokeMethod<String>('probeSavedOnvifTopics', {
        'cameraId': widget.cameraId,
      }).timeout(const Duration(seconds: 12));
      if (!mounted) return;
      setState(() => _eventTopicsState = switch (code) {
        'EVENT_TOPICS_ADVERTISED' =>
          'Camera lists event topics. A real motion transition is still unverified.',
        'EVENT_TOPICS_NOT_LISTED' =>
          'Camera event service replied without event topics.',
        'EVENT_ENDPOINT_UNVERIFIED' =>
          'The advertised event address did not match this saved camera.',
        'AUTH_REJECTED' => 'Camera rejected the saved device login for events.',
        'NO_WIFI' => 'Connect to the camera’s Wi-Fi network first.',
        _ => 'Camera event topics remain unverified ($code).',
      });
    } catch (_) {
      if (mounted) {
        setState(() => _eventTopicsState = 'Camera event topic check unavailable.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _probeSavedLiveEvents() async {
    if (_busy || !_connectionLoaded) return;
    setState(() {
      _busy = true;
      _liveEventState = 'Listening for camera events for up to 30 seconds…';
    });
    try {
      final code = await _channel.invokeMethod<String>(
        'probeSavedOnvifLiveEvents',
        {'cameraId': widget.cameraId},
      ).timeout(const Duration(seconds: 45));
      if (!mounted) return;
      setState(() => _liveEventState = switch (code) {
        'MOTION_START' =>
          'Camera-origin motion START received. Event recording is not armed yet.',
        'MOTION_END' =>
          'Camera-origin motion END received. A START still needs verification.',
        'PULL_IDLE_OK' =>
          'Camera event listener stayed connected; no notification arrived during this check.',
        'OTHER_NOTIFICATIONS' =>
          'Camera sent notifications, but none matched a verified motion transition.',
        'MOTION_TOPIC_UNMAPPED' =>
          'Camera sent a motion-topic message with no new mapped transition.',
        'MOTION_INITIALIZED_ONLY' =>
          'Camera sent an initial motion state; no new motion transition was observed.',
        'MOTION_DATA_UNMAPPED' =>
          'Camera sent a motion-topic update with fields A-NVR cannot map yet.',
        'PULL_ENDPOINT_UNVERIFIED' =>
          'Camera did not return a safe same-camera subscription address.',
        _ => 'Live camera event transition remains unverified ($code).',
      });
    } catch (_) {
      if (mounted) {
        setState(() => _liveEventState = 'Live event check unavailable.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _save() async {
    if (_busy) return;
    final name = _name.text.trim();
    if (name.isEmpty) {
      setState(() => _message = 'Enter a camera name.');
      return;
    }
    if (widget.enabled && !_enabled) {
      final approved = await showDialog<bool>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          title: const Text('Disable saved camera?'),
          content: const Text(
            'A-NVR will not start new recording or live view for this camera. '
            'Its existing recordings remain in this camera’s library.',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, false),
              child: const Text('Cancel'),
            ),
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, true),
              child: const Text('Disable camera'),
            ),
          ],
        ),
      );
      if (approved != true || !mounted) return;
    }
    setState(() {
      _busy = true;
      _message = 'Saving camera setup…';
    });
    try {
      await _channel
          .invokeMethod<String>('updateSavedCamera', {
            'cameraId': widget.cameraId,
            'name': name,
            'enabled': _enabled,
          })
          .timeout(const Duration(seconds: 8));
      if (mounted) Navigator.pop(context, true);
    } catch (_) {
      if (mounted) {
        setState(
          () => _message =
              'Camera setup could not be changed. Stop recording and try again.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _archive() async {
    if (_busy) return;
    final approved = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Remove this camera setup?'),
        content: const Text(
          'A-NVR will delete its saved device login and stop offering Live or Start. '
          'Existing recordings and images stay under this camera’s original ID '
          'in the archived library. This cannot be undone.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('Remove setup, keep media'),
          ),
        ],
      ),
    );
    if (approved != true || !mounted) return;
    setState(() {
      _busy = true;
      _message = 'Removing saved camera setup…';
    });
    try {
      final outcome = await _channel
          .invokeMethod<String>('archiveSavedCamera', {
            'cameraId': widget.cameraId,
            'confirmed': true,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted) return;
      if (outcome == 'CREDENTIAL_CLEANUP_PENDING') {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text(
              'Camera archived; protected login cleanup will retry.',
            ),
          ),
        );
      }
      Navigator.pop(context, true);
    } catch (_) {
      if (mounted) {
        setState(
          () => _message =
              'Camera removal could not finish. Stop recording and try again.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text('${widget.cameraName} setup')),
    body: Padding(
      padding: const EdgeInsets.all(16),
      child: ListView(
        children: [
          TextField(
            controller: _name,
            maxLength: 64,
            decoration: const InputDecoration(labelText: 'Camera display name'),
          ),
          SwitchListTile(
            title: const Text('Camera enabled'),
            value: _enabled,
            onChanged: _busy
                ? null
                : (value) => setState(() => _enabled = value),
          ),
          const Text('The camera ID and existing recordings stay together.'),
          Text(_capability),
          ElevatedButton(
            onPressed: _busy ? null : _save,
            child: const Text('Save camera setup'),
          ),
          const Divider(),
          const Text('Local camera connection'),
          if (!_connectionLoaded)
            const Text('Connection details loading or unavailable.'),
          if (_connectionLoaded) ...[
            TextField(
              controller: _host,
              decoration: const InputDecoration(
                labelText: 'Camera LAN IPv4 address',
              ),
            ),
            TextField(
              controller: _port,
              keyboardType: TextInputType.number,
              decoration: const InputDecoration(labelText: 'RTSP port'),
            ),
            TextField(
              controller: _path,
              decoration: const InputDecoration(labelText: 'RTSP path'),
            ),
            TextField(
              controller: _username,
              decoration: const InputDecoration(
                labelText: 'Camera device username',
              ),
            ),
            TextField(
              controller: _password,
              obscureText: true,
              enableSuggestions: false,
              autocorrect: false,
              decoration: const InputDecoration(
                labelText: 'New camera device password',
                helperText: 'Leave blank to keep the saved password.',
              ),
            ),
            ElevatedButton(
              onPressed: _busy ? null : _saveConnection,
              child: const Text('Save camera connection'),
            ),
            OutlinedButton(
              onPressed: _busy ? null : _probeSavedEvents,
              child: const Text('Check saved camera ONVIF events'),
            ),
            Text(_eventProbeState),
            OutlinedButton(
              onPressed: _busy ? null : _probeSavedEventTopics,
              child: const Text('Check saved camera event topics'),
            ),
            Text(_eventTopicsState),
            OutlinedButton(
              onPressed: _busy ? null : _probeSavedLiveEvents,
              child: const Text('Listen for camera events (30 seconds)'),
            ),
            Text(_liveEventState),
          ],
          const Divider(),
          const Text('Live Grid during recording'),
          const Text(
            'Use a separate camera stream. A-NVR enables it only after a visible frame and new saved recording segment both pass.',
          ),
          TextField(
            controller: _previewPath,
            decoration: const InputDecoration(
              labelText: 'Separate RTSP preview path',
              hintText: 'Enter a new path to replace a saved candidate',
            ),
          ),
          Text(_previewState),
          OutlinedButton(
            onPressed: _busy ? null : _savePreview,
            child: const Text('Save preview candidate'),
          ),
          OutlinedButton(
            onPressed: _busy ? null : _testPreview,
            child: const Text('Verify preview during recording'),
          ),
          const Divider(),
          OutlinedButton(
            onPressed: _busy ? null : _archive,
            child: const Text('Remove camera setup, keep media'),
          ),
          if (_message.isNotEmpty) Text(_message),
        ],
      ),
    ),
  );
}

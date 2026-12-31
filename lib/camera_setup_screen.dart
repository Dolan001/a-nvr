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

class _CameraSetupScreenState extends State<CameraSetupScreen> {
  static const _channel = MethodChannel('a_nvr/phase0');
  late final TextEditingController _name;
  final _host = TextEditingController();
  final _port = TextEditingController();
  final _path = TextEditingController();
  final _username = TextEditingController();
  final _password = TextEditingController();
  late bool _enabled;
  bool _busy = false;
  bool _connectionLoaded = false;
  String _message = '';
  String _capability = 'Stream capability: unknown until live view is tested.';

  @override
  void initState() {
    super.initState();
    _name = TextEditingController(text: widget.cameraName);
    _enabled = widget.enabled;
    _loadConnection();
    _loadCapability();
  }

  @override
  void dispose() {
    _name.dispose();
    _host.dispose();
    _port.dispose();
    _path.dispose();
    _username.dispose();
    _password.dispose();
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
          ],
          if (_message.isNotEmpty) Text(_message),
        ],
      ),
    ),
  );
}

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
  late bool _enabled;
  bool _busy = false;
  String _message = '';

  @override
  void initState() {
    super.initState();
    _name = TextEditingController(text: widget.cameraName);
    _enabled = widget.enabled;
  }

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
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
      child: Column(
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
          ElevatedButton(
            onPressed: _busy ? null : _save,
            child: const Text('Save camera setup'),
          ),
          if (_message.isNotEmpty) Text(_message),
        ],
      ),
    ),
  );
}

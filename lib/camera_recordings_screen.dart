import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// A camera-scoped, keyset-paged view of verified native recordings.
class CameraRecordingsScreen extends StatefulWidget {
  const CameraRecordingsScreen({
    super.key,
    required this.cameraId,
    required this.cameraName,
  });

  final String cameraId;
  final String cameraName;

  @override
  State<CameraRecordingsScreen> createState() => _CameraRecordingsScreenState();
}

class _CameraRecordingsScreenState extends State<CameraRecordingsScreen> {
  static const _channel = MethodChannel('a_nvr/phase0');
  static const _pageSize = 50;
  static final _uuid = RegExp(r'^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$');

  final List<_RecordingRow> _rows = [];
  bool _loading = false;
  bool _hasMore = true;
  String _message = '';
  int _generation = 0;

  @override
  void initState() {
    super.initState();
    _loadPage();
  }

  @override
  void dispose() {
    _generation++;
    super.dispose();
  }

  Future<void> _loadPage({bool restart = false}) async {
    if (_loading) return;
    if (!restart && !_hasMore) return;
    final generation = ++_generation;
    final cursor = restart || _rows.isEmpty ? null : _rows.last;
    setState(() {
      _loading = true;
      _message = '';
    });
    try {
      final raw = await _channel
          .invokeMethod<List<dynamic>>('listCameraSegments', {
            'cameraId': widget.cameraId,
            'limit': _pageSize,
            if (cursor != null) 'beforeStartUtc': cursor.startUtc,
            if (cursor != null) 'beforeId': cursor.id,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted || generation != _generation) return;
      final page = (raw ?? [])
          .whereType<Map>()
          .map(_RecordingRow.fromMap)
          .whereType<_RecordingRow>()
          .toList();
      setState(() {
        if (restart) _rows.clear();
        _rows.addAll(page);
        _hasMore = (raw?.length ?? 0) == _pageSize;
        _loading = false;
      });
    } catch (_) {
      if (!mounted || generation != _generation) return;
      setState(() {
        _loading = false;
        _message = 'Recordings could not be loaded.';
      });
    }
  }

  Future<void> _play(String segmentId) async {
    try {
      await _channel
          .invokeMethod<String>('playContinuousSegment', {
            'cameraId': widget.cameraId,
            'segmentId': segmentId,
          })
          .timeout(const Duration(seconds: 8));
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('This recording could not be opened.')),
      );
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text('${widget.cameraName} recordings')),
    body: Column(
      children: [
        TextButton(
          onPressed: _loading ? null : () => _loadPage(restart: true),
          child: const Text('Refresh recordings'),
        ),
        if (_message.isNotEmpty) Text(_message),
        Expanded(
          child: _rows.isEmpty && !_loading
              ? const Center(
                  child: Text('No verified recordings for this camera.'),
                )
              : ListView.builder(
                  itemCount: _rows.length + 1,
                  itemBuilder: (context, index) {
                    if (index == _rows.length) {
                      if (_loading) {
                        return const Center(child: CircularProgressIndicator());
                      }
                      if (!_hasMore) return const SizedBox.shrink();
                      return TextButton(
                        onPressed: _loadPage,
                        child: const Text('Load older recordings'),
                      );
                    }
                    final row = _rows[index];
                    final time = DateTime.fromMillisecondsSinceEpoch(
                      row.startUtc,
                    ).toLocal();
                    final seconds = (row.durationMs / 1000).round();
                    return ListTile(
                      key: ValueKey(row.id),
                      title: Text(
                        '${time.year}-${time.month.toString().padLeft(2, '0')}-'
                        '${time.day.toString().padLeft(2, '0')} '
                        '${time.hour.toString().padLeft(2, '0')}:'
                        '${time.minute.toString().padLeft(2, '0')}:'
                        '${time.second.toString().padLeft(2, '0')}',
                      ),
                      subtitle: Text(
                        '$seconds s · ${row.byteSize ~/ 1024} KiB · ${row.state}',
                      ),
                      trailing: const Icon(Icons.play_arrow),
                      onTap: () => _play(row.id),
                    );
                  },
                ),
        ),
      ],
    ),
  );
}

class _RecordingRow {
  const _RecordingRow(
    this.id,
    this.startUtc,
    this.durationMs,
    this.byteSize,
    this.state,
  );

  final String id;
  final int startUtc;
  final int durationMs;
  final int byteSize;
  final String state;

  static _RecordingRow? fromMap(Map<dynamic, dynamic> value) {
    final id = value['segmentId'];
    final start = value['startUtc'];
    final duration = value['durationMs'];
    final bytes = value['byteSize'];
    final state = value['state'];
    if (id is! String ||
        !_CameraRecordingsScreenState._uuid.hasMatch(id) ||
        start is! int ||
        start <= 0 ||
        duration is! int ||
        duration <= 0 ||
        bytes is! int ||
        bytes <= 0 ||
        (state != 'READY' && state != 'RECOVERED')) {
      return null;
    }
    return _RecordingRow(id, start, duration, bytes, state as String);
  }
}

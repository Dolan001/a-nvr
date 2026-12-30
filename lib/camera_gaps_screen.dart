import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Camera-scoped, lazy history of intervals without verified recording coverage.
class CameraGapsScreen extends StatefulWidget {
  const CameraGapsScreen({
    super.key,
    required this.cameraId,
    required this.cameraName,
  });

  final String cameraId;
  final String cameraName;

  @override
  State<CameraGapsScreen> createState() => _CameraGapsScreenState();
}

class _CameraGapsScreenState extends State<CameraGapsScreen> {
  static const _channel = MethodChannel('a_nvr/phase0');
  static const _pageSize = 50;
  static final _uuid = RegExp(r'^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$');

  final List<_GapRow> _rows = [];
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
    if (_loading || (!restart && !_hasMore)) return;
    final generation = ++_generation;
    final cursor = restart || _rows.isEmpty ? null : _rows.last;
    setState(() {
      _loading = true;
      _message = '';
    });
    try {
      final raw = await _channel
          .invokeMethod<List<dynamic>>('listCameraGaps', {
            'cameraId': widget.cameraId,
            'limit': _pageSize,
            if (cursor != null) 'beforeStartUtc': cursor.startUtc,
            if (cursor != null) 'beforeId': cursor.id,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted || generation != _generation) return;
      final page = (raw ?? [])
          .whereType<Map>()
          .map(_GapRow.fromMap)
          .whereType<_GapRow>()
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
        _message = 'Coverage gaps could not be loaded.';
      });
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text('${widget.cameraName} coverage gaps')),
    body: Column(
      children: [
        const Padding(
          padding: EdgeInsets.all(12),
          child: Text(
            'These intervals have no verified recording coverage. '
            'A camera event feed was not checked by this list.',
          ),
        ),
        TextButton(
          onPressed: _loading ? null : () => _loadPage(restart: true),
          child: const Text('Refresh coverage gaps'),
        ),
        if (_message.isNotEmpty) Text(_message),
        Expanded(
          child: _rows.isEmpty && !_loading
              ? const Center(child: Text('No recorded gaps for this camera.'))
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
                        child: const Text('Load older gaps'),
                      );
                    }
                    final row = _rows[index];
                    final start = DateTime.fromMillisecondsSinceEpoch(
                      row.startUtc,
                    ).toLocal();
                    final end = row.endUtc;
                    final duration = end == null
                        ? 'end unknown'
                        : '${((end - row.startUtc) / 1000).round()} s';
                    return ListTile(
                      key: ValueKey(row.id),
                      title: Text('${_stamp(start)} · $duration'),
                      subtitle: Text(
                        '${row.label} · '
                        '${row.certainty == 'UNCERTAIN' ? 'Time uncertain' : 'Phone receive time'}',
                      ),
                    );
                  },
                ),
        ),
      ],
    ),
  );

  String _stamp(DateTime value) =>
      '${value.year}-${value.month.toString().padLeft(2, '0')}-'
      '${value.day.toString().padLeft(2, '0')} '
      '${value.hour.toString().padLeft(2, '0')}:'
      '${value.minute.toString().padLeft(2, '0')}:'
      '${value.second.toString().padLeft(2, '0')}';
}

class _GapRow {
  const _GapRow(
    this.id,
    this.startUtc,
    this.endUtc,
    this.label,
    this.certainty,
  );

  final String id;
  final int startUtc;
  final int? endUtc;
  final String label;
  final String certainty;

  static _GapRow? fromMap(Map<dynamic, dynamic> value) {
    final id = value['gapId'];
    final start = value['startUtc'];
    final end = value['endUtc'];
    final reason = value['reason'];
    final certainty = value['certainty'];
    if (id is! String ||
        !_CameraGapsScreenState._uuid.hasMatch(id) ||
        start is! int ||
        start <= 0 ||
        (end != null && (end is! int || end < start)) ||
        reason is! String ||
        certainty is! String) {
      return null;
    }
    final label = switch (reason) {
      'CONNECTING' => 'Connecting to camera',
      'RECONNECT' => 'Camera connection interrupted',
      'SOURCE_DISCONTINUITY' => 'Source timestamp discontinuity',
      'PROCESS_INTERRUPTED' => 'Recorder process interrupted',
      'STOPPED_DURING_OUTAGE' => 'Stopped while camera unavailable',
      _ => 'Recording interruption',
    };
    return _GapRow(id, start, end as int?, label, certainty);
  }
}

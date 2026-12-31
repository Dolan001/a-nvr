import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'camera_gaps_screen.dart';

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
  DateTime? _selectedDay;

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
    final day = _selectedDay;
    final fromUtc = day == null
        ? null
        : DateTime(day.year, day.month, day.day).millisecondsSinceEpoch;
    final toUtc = day == null
        ? null
        : DateTime(day.year, day.month, day.day + 1).millisecondsSinceEpoch;
    setState(() {
      _loading = true;
      _message = '';
    });
    try {
      final request = <String, Object?>{
        'cameraId': widget.cameraId,
        'limit': _pageSize,
        if (cursor != null) 'beforeStartUtc': cursor.startUtc,
        if (cursor != null) 'beforeId': cursor.id,
      };
      if (fromUtc != null && toUtc != null) {
        request['fromUtc'] = fromUtc;
        request['toUtc'] = toUtc;
      }
      final raw = await _channel
          .invokeMethod<List<dynamic>>('listCameraSegments', request)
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

  void _selectDay(DateTime? day) {
    if (_selectedDay == day) return;
    _generation++;
    setState(() {
      _selectedDay = day;
      _rows.clear();
      _loading = false;
      _hasMore = true;
      _message = '';
    });
    _loadPage();
  }

  Future<void> _pickDay() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      firstDate: DateTime(2000),
      lastDate: now,
      initialDate: _selectedDay ?? now,
    );
    if (picked != null && mounted) _selectDay(picked);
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

  Future<void> _setPinned(_RecordingRow row) async {
    if (row.pinned) {
      final approved = await showDialog<bool>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          title: const Text('Unpin recording?'),
          content: const Text(
            'This recording may become eligible for rolling cleanup when recording resumes.',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, false),
              child: const Text('Cancel'),
            ),
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, true),
              child: const Text('Unpin'),
            ),
          ],
        ),
      );
      if (approved != true || !mounted) return;
    }
    try {
      await _channel
          .invokeMethod<String>('setContinuousSegmentPinned', {
            'cameraId': widget.cameraId,
            'segmentId': row.id,
            'pinned': !row.pinned,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted) return;
      setState(() => row.pinned = !row.pinned);
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Recording protection could not be changed.'),
        ),
      );
    }
  }

  Future<void> _delete(_RecordingRow row) async {
    final approved = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Delete recording?'),
        content: const Text(
          'This permanently removes the selected recording from this phone.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('Delete recording'),
          ),
        ],
      ),
    );
    if (approved != true || !mounted) return;
    try {
      await _channel
          .invokeMethod<String>('deleteContinuousSegment', {
            'cameraId': widget.cameraId,
            'segmentId': row.id,
          })
          .timeout(const Duration(seconds: 8));
      if (!mounted) return;
      setState(() => _rows.remove(row));
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Recording could not be deleted.')),
      );
    }
  }

  Future<void> _export(_RecordingRow row) async {
    try {
      await _channel
          .invokeMethod<String>('exportContinuousSegment', {
            'cameraId': widget.cameraId,
            'segmentId': row.id,
          })
          .timeout(const Duration(seconds: 8));
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Recording export could not be opened.')),
      );
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text('${widget.cameraName} recordings'),
      actions: [IconButton(
        tooltip: 'Choose another camera',
        icon: const Icon(Icons.swap_horiz),
        onPressed: () => Navigator.of(context).pop(),
      )],
    ),
    body: Column(
      children: [
        Row(
          children: [
            TextButton(
              onPressed: _pickDay,
              child: Text(
                _selectedDay == null
                    ? 'Filter by day'
                    : 'Day: ${_selectedDay!.year}-${_selectedDay!.month.toString().padLeft(2, '0')}-${_selectedDay!.day.toString().padLeft(2, '0')}',
              ),
            ),
            if (_selectedDay != null)
              TextButton(
                onPressed: () => _selectDay(null),
                child: const Text('All dates'),
              ),
          ],
        ),
        TextButton(
          onPressed: _loading ? null : () => _loadPage(restart: true),
          child: const Text('Refresh recordings'),
        ),
        TextButton(
          onPressed: () => Navigator.of(context).push(
            MaterialPageRoute<void>(
              builder: (_) => CameraGapsScreen(
                cameraId: widget.cameraId,
                cameraName: widget.cameraName,
              ),
            ),
          ),
          child: const Text('Coverage gaps'),
        ),
        if (_message.isNotEmpty) Text(_message),
        Expanded(
          child: _rows.isEmpty && !_loading
              ? Center(
                  child: Text(
                    _selectedDay == null
                        ? 'No verified recordings for this camera.'
                        : 'No verified recordings for this camera on this day.',
                  ),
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
                        '$seconds s · ${row.byteSize ~/ 1024} KiB · ${row.state}'
                        '${row.pinned ? ' · Pinned' : ''}',
                      ),
                      trailing: PopupMenuButton<String>(
                        tooltip: 'Recording actions',
                        onSelected: (action) {
                          if (action == 'pin') _setPinned(row);
                          if (action == 'delete') _delete(row);
                          if (action == 'export') _export(row);
                        },
                        itemBuilder: (_) => [
                          PopupMenuItem(
                            value: 'pin',
                            child: Text(
                              row.pinned ? 'Unpin recording' : 'Pin recording',
                            ),
                          ),
                          if (!row.pinned)
                            const PopupMenuItem(
                              value: 'delete',
                              child: Text('Delete recording'),
                            ),
                          const PopupMenuItem(
                            value: 'export',
                            child: Text('Export recording'),
                          ),
                        ],
                      ),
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
  _RecordingRow(
    this.id,
    this.startUtc,
    this.durationMs,
    this.byteSize,
    this.state,
    this.pinned,
  );

  final String id;
  final int startUtc;
  final int durationMs;
  final int byteSize;
  final String state;
  bool pinned;

  static _RecordingRow? fromMap(Map<dynamic, dynamic> value) {
    final id = value['segmentId'];
    final start = value['startUtc'];
    final duration = value['durationMs'];
    final bytes = value['byteSize'];
    final state = value['state'];
    final pinned = value['pinned'];
    if (id is! String ||
        !_CameraRecordingsScreenState._uuid.hasMatch(id) ||
        start is! int ||
        start <= 0 ||
        duration is! int ||
        duration <= 0 ||
        bytes is! int ||
        bytes <= 0 ||
        (state != 'READY' && state != 'RECOVERED') ||
        pinned is! bool) {
      return null;
    }
    return _RecordingRow(id, start, duration, bytes, state as String, pinned);
  }
}

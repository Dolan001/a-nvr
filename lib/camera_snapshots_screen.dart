import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart' show ScrollCacheExtent;
import 'package:flutter/services.dart';

/// Camera-scoped, lazy list of native-verified private JPEG images.
class CameraSnapshotsScreen extends StatefulWidget {
  const CameraSnapshotsScreen({
    super.key,
    required this.cameraId,
    required this.cameraName,
  });

  final String cameraId;
  final String cameraName;

  @override
  State<CameraSnapshotsScreen> createState() => _CameraSnapshotsScreenState();
}

class _CameraSnapshotsScreenState extends State<CameraSnapshotsScreen> {
  static const _channel = MethodChannel('a_nvr/phase0');
  static const _pageSize = 50;
  final _rows = <_ImageRow>[];
  bool _loading = false;
  bool _hasMore = true;
  String _message = '';
  int _generation = 0;
  DateTime? _selectedDay;
  String? _selectedReason;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _generation++;
    super.dispose();
  }

  Future<void> _load({bool restart = false}) async {
    if (_loading || (!restart && !_hasMore)) return;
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
        if (cursor != null) 'beforeUtc': cursor.utc,
        if (cursor != null) 'beforeId': cursor.id,
        if (_selectedReason != null) 'captureReason': _selectedReason,
      };
      if (fromUtc != null && toUtc != null) {
        request['fromUtc'] = fromUtc;
        request['toUtc'] = toUtc;
      }
      final raw = await _channel
          .invokeMethod<List<dynamic>>('listCameraSnapshots', request)
          .timeout(const Duration(seconds: 8));
      if (!mounted || generation != _generation) return;
      final page = (raw ?? [])
          .whereType<Map>()
          .map((row) {
            final id = row['imageId'];
            final utc = row['capturedUtc'];
            final width = row['width'];
            final height = row['height'];
            final pinned = row['pinned'];
            final reason = row['captureReason'];
            if (id is! String ||
                utc is! int ||
                utc <= 0 ||
                width is! int ||
                height is! int ||
                width <= 0 ||
                height <= 0 ||
                pinned is! bool) {
              return null;
            }
            return _ImageRow(id, utc, width, height, pinned,
                reason is String && const {'MANUAL', 'INTERVAL', 'UNKNOWN'}.contains(reason)
                    ? reason : 'UNKNOWN');
          })
          .whereType<_ImageRow>()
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
        _message = 'Images could not be loaded.';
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
    _load();
  }

  void _selectReason(String? reason) {
    if (_selectedReason == reason) return;
    _generation++;
    setState(() {
      _selectedReason = reason;
      _rows.clear();
      _loading = false;
      _hasMore = true;
      _message = '';
    });
    _load();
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

  Future<void> _open(String imageId) async {
    try {
      await _channel
          .invokeMethod<String>('openCameraSnapshot', {
            'cameraId': widget.cameraId,
            'imageId': imageId,
          })
          .timeout(const Duration(seconds: 8));
    } catch (_) {
      if (mounted) setState(() => _message = 'This image could not be opened.');
    }
  }

  Future<void> _setPinned(_ImageRow row) async {
    if (row.pinned) {
      final approved = await showDialog<bool>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          title: const Text('Unpin image?'),
          content: const Text('This image may become eligible for cleanup.'),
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
          .invokeMethod<String>('setCameraSnapshotPinned', {
            'cameraId': widget.cameraId,
            'imageId': row.id,
            'pinned': !row.pinned,
          })
          .timeout(const Duration(seconds: 8));
      if (mounted) setState(() => row.pinned = !row.pinned);
    } catch (_) {
      if (mounted) {
        setState(() => _message = 'Image protection could not change.');
      }
    }
  }

  Future<void> _delete(_ImageRow row) async {
    final approved = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Delete image?'),
        content: const Text(
          'This permanently removes this image from the phone.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('Delete image'),
          ),
        ],
      ),
    );
    if (approved != true || !mounted) return;
    try {
      await _channel
          .invokeMethod<String>('deleteCameraSnapshot', {
            'cameraId': widget.cameraId,
            'imageId': row.id,
          })
          .timeout(const Duration(seconds: 8));
      if (mounted) setState(() => _rows.remove(row));
    } catch (_) {
      if (mounted) setState(() => _message = 'Image could not be deleted.');
    }
  }

  Future<void> _export(_ImageRow row) async {
    try {
      await _channel
          .invokeMethod<String>('exportCameraSnapshot', {
            'cameraId': widget.cameraId,
            'imageId': row.id,
          })
          .timeout(const Duration(seconds: 8));
    } catch (_) {
      if (mounted) setState(() => _message = 'Image export could not open.');
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text('${widget.cameraName} images'),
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
                    ? 'Filter images by day'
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
        DropdownButton<String>(
          value: _selectedReason ?? 'ALL',
          items: const [
            DropdownMenuItem(value: 'ALL', child: Text('All image sources')),
            DropdownMenuItem(value: 'MANUAL', child: Text('Manual images')),
            DropdownMenuItem(value: 'INTERVAL', child: Text('Scheduled images')),
            DropdownMenuItem(value: 'UNKNOWN', child: Text('Unknown origin')),
          ],
          onChanged: (value) => _selectReason(value == 'ALL' ? null : value),
        ),
        TextButton(
          onPressed: _loading ? null : () => _load(restart: true),
          child: const Text('Refresh images'),
        ),
        if (_message.isNotEmpty) Text(_message),
        Expanded(
          child: _rows.isEmpty && !_loading
              ? const Center(child: Text('No verified images for this camera.'))
              : GridView.builder(
                  scrollCacheExtent: const ScrollCacheExtent.pixels(0),
                  gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                    maxCrossAxisExtent: 240,
                    childAspectRatio: 0.75,
                  ),
                  itemCount: _rows.length + 1,
                  itemBuilder: (context, index) {
                    if (index == _rows.length) {
                      if (_loading) return const CircularProgressIndicator();
                      if (!_hasMore) return const SizedBox.shrink();
                      return TextButton(
                        onPressed: _load,
                        child: const Text('Load older images'),
                      );
                    }
                    final row = _rows[index];
                    final time = DateTime.fromMillisecondsSinceEpoch(
                      row.utc,
                    ).toLocal();
                    return Card(
                      key: ValueKey(row.id),
                      child: Column(children: [
                        Expanded(child: Stack(children: [
                          Positioned.fill(child: AndroidView(
                            key: ValueKey('thumbnail-${row.id}'),
                            viewType: 'a_nvr/image_thumbnail',
                            creationParams: {
                              'cameraId': widget.cameraId,
                              'imageId': row.id,
                            },
                            creationParamsCodec: const StandardMessageCodec(),
                          )),
                          Positioned.fill(child: Semantics(
                            label: 'Open camera image',
                            button: true,
                            child: GestureDetector(
                              behavior: HitTestBehavior.opaque,
                              onTap: () => _open(row.id),
                            ),
                          )),
                        ])),
                        Text(
                          '${time.year}-${time.month.toString().padLeft(2, '0')}-'
                          '${time.day.toString().padLeft(2, '0')} '
                          '${time.hour.toString().padLeft(2, '0')}:'
                          '${time.minute.toString().padLeft(2, '0')}',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                        Row(children: [
                          Expanded(child: Text(
                            '${row.width} × ${row.height}'
                            ' · ${switch (row.reason) {
                              'MANUAL' => 'Manual',
                              'INTERVAL' => 'Scheduled',
                              _ => 'Origin unknown',
                            }}${row.pinned ? ' · Pinned' : ''}',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          )),
                          PopupMenuButton<String>(
                        tooltip: 'Image actions',
                        onSelected: (action) {
                          if (action == 'pin') _setPinned(row);
                          if (action == 'delete') _delete(row);
                          if (action == 'export') _export(row);
                        },
                        itemBuilder: (_) => [
                          PopupMenuItem(
                            value: 'pin',
                            child: Text(
                              row.pinned ? 'Unpin image' : 'Pin image',
                            ),
                          ),
                          const PopupMenuItem(
                            value: 'export',
                            child: Text('Export image locally'),
                          ),
                          if (!row.pinned)
                            const PopupMenuItem(
                              value: 'delete',
                              child: Text('Delete image'),
                            ),
                        ],
                          ),
                        ]),
                      ]),
                    );
                  },
                ),
        ),
      ],
    ),
  );
}

class _ImageRow {
  _ImageRow(this.id, this.utc, this.width, this.height, this.pinned,
      this.reason);
  final String id;
  final int utc;
  final int width;
  final int height;
  bool pinned;
  final String reason;
}

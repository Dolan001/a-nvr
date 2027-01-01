import 'dart:math';

import 'package:flutter/services.dart';

/// Read-only versioned Android bridge methods.
class BridgeV1Client {
  BridgeV1Client({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel('local_nvr/methods/v1');

  final MethodChannel _channel;

  Future<BridgeCapabilities> getCapabilities() async {
    final requestId = _requestId();
    final response = await _channel
        .invokeMapMethod<Object?, Object?>('getCapabilities', {
          'v': 1,
          'requestId': requestId,
          'args': <String, Object?>{},
        })
        .timeout(const Duration(seconds: 8));
    if (response == null ||
        response['v'] != 1 ||
        response['requestId'] != requestId) {
      throw const FormatException('Invalid bridge response.');
    }
    if (response['ok'] != true) {
      final error = response['error'];
      final code = error is Map ? error['code'] : null;
      throw PlatformException(
        code: code is String ? code : 'BRIDGE_ERROR',
        message: 'Capability check failed.',
      );
    }
    final data = response['data'];
    if (data is! Map) throw const FormatException('Invalid capabilities.');
    return BridgeCapabilities.fromMap(data);
  }

  Future<List<BridgeCamera>> listCameras() async {
    final requestId = _requestId();
    final response = await _channel
        .invokeMapMethod<Object?, Object?>('listCameras', {
          'v': 1,
          'requestId': requestId,
          'args': <String, Object?>{},
        })
        .timeout(const Duration(seconds: 8));
    if (response == null ||
        response['v'] != 1 ||
        response['requestId'] != requestId) {
      throw const FormatException('Invalid bridge response.');
    }
    if (response['ok'] != true) {
      final error = response['error'];
      final code = error is Map ? error['code'] : null;
      throw PlatformException(
        code: code is String ? code : 'BRIDGE_ERROR',
        message: 'Camera list failed.',
      );
    }
    final data = response['data'];
    final rows = data is Map ? data['cameras'] : null;
    if (rows is! List) throw const FormatException('Invalid camera list.');
    return List<BridgeCamera>.unmodifiable(
      rows.map((row) => BridgeCamera.fromMap(row)),
    );
  }

  Future<BridgeRecorderState> getRecorderState(String cameraId) async {
    final requestId = _requestId();
    final response = await _channel
        .invokeMapMethod<Object?, Object?>('getRecorderState', {
          'v': 1,
          'requestId': requestId,
          'args': {'cameraId': cameraId},
        })
        .timeout(const Duration(seconds: 8));
    if (response == null ||
        response['v'] != 1 ||
        response['requestId'] != requestId) {
      throw const FormatException('Invalid bridge response.');
    }
    if (response['ok'] != true) {
      final error = response['error'];
      final code = error is Map ? error['code'] : null;
      throw PlatformException(
        code: code is String ? code : 'BRIDGE_ERROR',
        message: 'Recorder state is unavailable.',
      );
    }
    return BridgeRecorderState.fromMap(response['data']);
  }

  static String _requestId() {
    final random = Random.secure();
    final bytes = List<int>.generate(16, (_) => random.nextInt(256));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    final hex = bytes
        .map((value) => value.toRadixString(16).padLeft(2, '0'))
        .join();
    return '${hex.substring(0, 8)}-${hex.substring(8, 12)}-'
        '${hex.substring(12, 16)}-${hex.substring(16, 20)}-'
        '${hex.substring(20)}';
  }
}

class BridgeRecorderState {
  const BridgeRecorderState({
    required this.cameraId,
    required this.state,
    required this.desired,
    required this.active,
    required this.mode,
    required this.lastPacketUtc,
    required this.lastWriteUtc,
    required this.lastDurableEndUtc,
    required this.lastErrorCode,
    required this.gap,
    required this.lanReachability,
    required this.wanValidation,
    required this.routeKind,
  });

  final String cameraId;
  final String state;
  final bool desired;
  final bool active;
  final String mode;
  final int? lastPacketUtc;
  final int? lastWriteUtc;
  final int? lastDurableEndUtc;
  final String? lastErrorCode;
  final Map<String, Object?>? gap;
  final String lanReachability;
  final String wanValidation;
  final String routeKind;

  static BridgeRecorderState fromMap(Object? value) {
    if (value is! Map ||
        value.keys.toSet().length != 13 ||
        !value.keys.toSet().containsAll(const {
          'cameraId',
          'state',
          'desired',
          'active',
          'mode',
          'lastPacketUtc',
          'lastWriteUtc',
          'lastDurableEndUtc',
          'lastErrorCode',
          'gap',
          'lanReachability',
          'wanValidation',
          'routeKind',
        }) ||
        value['cameraId'] is! String ||
        value['state'] is! String ||
        value['desired'] is! bool ||
        value['active'] is! bool ||
        value['mode'] is! String ||
        !_nullableInt(value['lastPacketUtc']) ||
        !_nullableInt(value['lastWriteUtc']) ||
        !_nullableInt(value['lastDurableEndUtc']) ||
        !_nullableString(value['lastErrorCode']) ||
        !_validGap(value['gap']) ||
        !const {
          'UNKNOWN',
          'REACHABLE',
          'UNREACHABLE',
        }.contains(value['lanReachability']) ||
        !const {
          'UNKNOWN',
          'VALIDATED',
          'NOT_VALIDATED',
        }.contains(value['wanValidation']) ||
        !const {
          'WIFI',
          'ETHERNET',
          'VPN',
          'NONE',
          'UNKNOWN',
        }.contains(value['routeKind'])) {
      throw const FormatException('Invalid recorder state.');
    }
    return BridgeRecorderState(
      cameraId: value['cameraId'] as String,
      state: value['state'] as String,
      desired: value['desired'] as bool,
      active: value['active'] as bool,
      mode: value['mode'] as String,
      lastPacketUtc: value['lastPacketUtc'] as int?,
      lastWriteUtc: value['lastWriteUtc'] as int?,
      lastDurableEndUtc: value['lastDurableEndUtc'] as int?,
      lastErrorCode: value['lastErrorCode'] as String?,
      gap: value['gap'] == null
          ? null
          : Map<String, Object?>.unmodifiable(
              (value['gap'] as Map).cast<String, Object?>(),
            ),
      lanReachability: value['lanReachability'] as String,
      wanValidation: value['wanValidation'] as String,
      routeKind: value['routeKind'] as String,
    );
  }

  static bool _nullableInt(Object? value) => value == null || value is int;
  static bool _nullableString(Object? value) =>
      value == null || value is String;
  static bool _validGap(Object? value) =>
      value == null ||
      value is Map &&
          value.length == 3 &&
          value['startUtc'] is int &&
          _nullableInt(value['endUtc']) &&
          value['reason'] is String;
}

class BridgeCamera {
  const BridgeCamera({
    required this.cameraId,
    required this.name,
    required this.enabled,
    required this.archived,
  });

  final String cameraId;
  final String name;
  final bool enabled;
  final bool archived;

  static BridgeCamera fromMap(Object? value) {
    if (value is! Map ||
        value.length != 4 ||
        value['cameraId'] is! String ||
        value['name'] is! String ||
        value['enabled'] is! bool ||
        value['archived'] is! bool) {
      throw const FormatException('Invalid camera view.');
    }
    return BridgeCamera(
      cameraId: value['cameraId'] as String,
      name: value['name'] as String,
      enabled: value['enabled'] as bool,
      archived: value['archived'] as bool,
    );
  }
}

class BridgeCapabilities {
  const BridgeCapabilities({
    required this.androidApi,
    required this.notificationPermission,
    required this.supportedMethods,
    required this.videoContainers,
    required this.imageFormats,
  });

  final int androidApi;
  final String notificationPermission;
  final List<String> supportedMethods;
  final List<String> videoContainers;
  final List<String> imageFormats;

  static BridgeCapabilities fromMap(Map data) {
    final api = data['androidApi'];
    final permission = data['notificationPermission'];
    final methods = data['supportedMethods'];
    final video = data['videoContainers'];
    final images = data['imageFormats'];
    if (api is! int ||
        api < 1 ||
        permission is! String ||
        !const {'GRANTED', 'DENIED', 'NOT_REQUIRED'}.contains(permission) ||
        methods is! List ||
        methods.any((item) => item is! String) ||
        video is! List ||
        video.any((item) => item is! String) ||
        images is! List ||
        images.any((item) => item is! String)) {
      throw const FormatException('Invalid capabilities.');
    }
    return BridgeCapabilities(
      androidApi: api,
      notificationPermission: permission,
      supportedMethods: List<String>.unmodifiable(methods),
      videoContainers: List<String>.unmodifiable(video),
      imageFormats: List<String>.unmodifiable(images),
    );
  }
}

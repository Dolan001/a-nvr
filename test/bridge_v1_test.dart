import 'package:a_nvr/bridge_v1.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('local_nvr/methods/v1');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  tearDown(() => messenger.setMockMethodCallHandler(channel, null));

  test('capabilities use a matching v1 UUID envelope', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'getCapabilities');
      final request = call.arguments as Map;
      expect(request.keys.toSet(), {'v', 'requestId', 'args'});
      expect(request['v'], 1);
      expect(
        request['requestId'],
        matches(
          RegExp(
            r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$',
          ),
        ),
      );
      expect(request['args'], isEmpty);
      return {
        'v': 1,
        'requestId': request['requestId'],
        'ok': true,
        'data': {
          'androidApi': 33,
          'notificationPermission': 'GRANTED',
          'supportedMethods': ['getCapabilities'],
          'videoContainers': ['mkv'],
          'imageFormats': ['jpeg'],
        },
      };
    });
    final capability = await BridgeV1Client().getCapabilities();
    expect(capability.androidApi, 33);
    expect(capability.notificationPermission, 'GRANTED');
    expect(capability.supportedMethods, ['getCapabilities']);
    expect(capability.videoContainers, ['mkv']);
  });

  test('wrong request ID is rejected', () async {
    messenger.setMockMethodCallHandler(
      channel,
      (call) async => {
        'v': 1,
        'requestId': '123e4567-e89b-12d3-a456-426614174000',
        'ok': true,
        'data': <String, Object?>{},
      },
    );
    await expectLater(
      BridgeV1Client().getCapabilities(),
      throwsFormatException,
    );
  });

  test('camera list keeps only typed, sanitized camera views', () async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'listCameras');
      final request = call.arguments as Map;
      expect(request['v'], 1);
      expect(request['args'], isEmpty);
      return {
        'v': 1,
        'requestId': request['requestId'],
        'ok': true,
        'data': {
          'cameras': [
            {
              'cameraId': cameraId,
              'name': 'Archived fixture',
              'enabled': false,
              'archived': true,
            },
          ],
        },
      };
    });
    final cameras = await BridgeV1Client().listCameras();
    expect(cameras.single.cameraId, cameraId);
    expect(cameras.single.archived, true);
    expect(cameras.single.enabled, false);
  });

  test('camera list rejects unexpected credential fields', () async {
    messenger.setMockMethodCallHandler(
      channel,
      (call) async => {
        'v': 1,
        'requestId': (call.arguments as Map)['requestId'],
        'ok': true,
        'data': {
          'cameras': [
            {
              'cameraId': '123e4567-e89b-12d3-a456-426614174000',
              'name': 'Fixture',
              'enabled': true,
              'archived': false,
              'password': 'synthetic-secret',
            },
          ],
        },
      },
    );
    await expectLater(BridgeV1Client().listCameras(), throwsFormatException);
  });

  test('recorder state keeps measured and unknown health separate', () async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'getRecorderState');
      final request = call.arguments as Map;
      expect(request['args'], {'cameraId': cameraId});
      return {
        'v': 1,
        'requestId': request['requestId'],
        'ok': true,
        'data': {
          'cameraId': cameraId,
          'state': 'RECORDING',
          'desired': true,
          'active': true,
          'mode': 'CONTINUOUS',
          'lastPacketUtc': 123,
          'lastWriteUtc': 124,
          'lastDurableEndUtc': null,
          'lastErrorCode': null,
          'gap': null,
          'lanReachability': 'UNKNOWN',
          'wanValidation': 'UNKNOWN',
          'routeKind': 'WIFI',
        },
      };
    });
    final state = await BridgeV1Client().getRecorderState(cameraId);
    expect(state.lastPacketUtc, 123);
    expect(state.lastWriteUtc, 124);
    expect(state.lastDurableEndUtc, isNull);
    expect(state.lanReachability, 'UNKNOWN');
  });

  test('fixed error code is preserved without native message', () async {
    messenger.setMockMethodCallHandler(
      channel,
      (call) async => {
        'v': 1,
        'requestId': (call.arguments as Map)['requestId'],
        'ok': false,
        'error': {
          'code': 'VERSION_UNSUPPORTED',
          'message': 'ignored',
          'retryable': false,
        },
      },
    );
    await expectLater(
      BridgeV1Client().getCapabilities(),
      throwsA(
        isA<PlatformException>().having(
          (error) => error.code,
          'code',
          'VERSION_UNSUPPORTED',
        ),
      ),
    );
  });
}

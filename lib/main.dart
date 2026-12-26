import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

void main() => runApp(const ANvrApp());

class ANvrApp extends StatelessWidget {
  const ANvrApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'A-NVR',
    theme: ThemeData(colorScheme: ColorScheme.fromSeed(seedColor: Colors.blue)),
    home: const FeasibilityScreen(),
  );
}

class FeasibilityScreen extends StatefulWidget {
  const FeasibilityScreen({super.key});

  @override
  State<FeasibilityScreen> createState() => _FeasibilityScreenState();
}

class _FeasibilityScreenState extends State<FeasibilityScreen> {
  static const _channel = MethodChannel('a_nvr/phase0');
  late final Future<int?> _androidApi = _readAndroidApi();

  Future<int?> _readAndroidApi() async {
    try {
      final result = await _channel.invokeMapMethod<String, Object?>(
        'getPhaseZeroEnvironment',
      );
      return result?['androidApi'] as int?;
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('A-NVR')),
    body: SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Phase 0: feasibility',
              style: Theme.of(context).textTheme.headlineSmall,
            ),
            const SizedBox(height: 16),
            const Text('Recording unavailable'),
            const SizedBox(height: 8),
            const Text(
              'The native stream writer and foreground recording service have not been validated. '
              'This app does not record video yet.',
            ),
            const SizedBox(height: 24),
            FutureBuilder<int?>(
              future: _androidApi,
              builder: (context, snapshot) => Text(
                snapshot.hasData
                    ? 'Android API ${snapshot.data}'
                    : 'Android device information unavailable',
              ),
            ),
          ],
        ),
      ),
    ),
  );
}

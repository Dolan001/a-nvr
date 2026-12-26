package com.example.a_nvr

import android.os.Build
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "a_nvr/phase0")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "getPhaseZeroEnvironment" -> result.success(mapOf(
                        "androidApi" to Build.VERSION.SDK_INT,
                        "ffmpegLoaded" to loadFfmpegLibraries(),
                    ))
                    else -> result.notImplemented()
                }
            }
    }

    private fun loadFfmpegLibraries(): Boolean = try {
        System.loadLibrary("avutil")
        System.loadLibrary("avcodec")
        System.loadLibrary("avformat")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }
}

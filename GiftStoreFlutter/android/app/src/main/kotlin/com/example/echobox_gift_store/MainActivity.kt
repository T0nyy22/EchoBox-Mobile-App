package com.example.echobox_gift_store

import android.content.Intent
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {

    companion object {
        private const val DEEP_LINK_CHANNEL = "echobox/gift_store_deep_links"
        private const val METHOD_GET_INITIAL_LINK = "getInitialLink"
        private const val METHOD_ON_DEEP_LINK = "onDeepLink"
    }

    private var deepLinkChannel: MethodChannel? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        deepLinkChannel = MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            DEEP_LINK_CHANNEL
        ).also { channel ->
            channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    METHOD_GET_INITIAL_LINK -> result.success(intent?.dataString)
                    else -> result.notImplemented()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Forward echogift://browse to Flutter so an already-running app
        // returns to the Gift Store screen. This also covers host-only links
        // that Flutter's built-in path-based deep linking does not surface.
        deepLinkChannel?.invokeMethod(METHOD_ON_DEEP_LINK, intent.dataString)
    }
}

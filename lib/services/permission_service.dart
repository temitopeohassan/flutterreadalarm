import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:permission_handler/permission_handler.dart';

import 'event_log.dart';

/// Keys of the permissions the alarm needs, as shown in onboarding and in
/// Settings → Alarm health. 'autoStart' has no Android API; the app tracks
/// the user's confirmation itself.
const permissionKeys = ['notifications', 'exactAlarm', 'battery', 'autoStart'];

abstract class PermissionService {
  /// Current status of every key except 'autoStart'.
  Future<Map<String, bool>> status();

  /// Asks for [key]. Some requests open a system settings page; call
  /// [status] again when the app resumes.
  Future<void> request(String key);

  Future<void> openAppSettings();

  /// Opens the phone maker's auto-start setting, or the closest page found.
  Future<AutoStartPage> openAutoStartSettings();
}

/// Which page [PermissionService.openAutoStartSettings] opened.
enum AutoStartPage {
  /// The maker's auto-start list (e.g. Phone Master's on Tecno).
  autoStart,

  /// The maker's battery screen with background limits (brands with no
  /// auto-start list, such as Samsung).
  battery,

  /// The maker's phone-manager app, at its home screen.
  phoneManager,

  /// Android's app info page for ReadAlarm (no maker screen found).
  appInfo,
}

/// Whether this is an iPhone (or iPad).
bool get onIOS => defaultTargetPlatform == TargetPlatform.iOS;

/// Android-only settings: they don't exist on iPhone, which reports them
/// as granted and doesn't show them.
const androidOnlyPermissionKeys = {'exactAlarm', 'battery', 'autoStart'};

IOSFlutterLocalNotificationsPlugin? get _iosNotifications =>
    FlutterLocalNotificationsPlugin().resolvePlatformSpecificImplementation<
        IOSFlutterLocalNotificationsPlugin>();

class AndroidPermissionService implements PermissionService {
  @override
  Future<Map<String, bool>> status() async {
    if (onIOS) {
      // The alarm rings as a notification on iPhone.
      final options = await _iosNotifications?.checkPermissions();
      return {
        'notifications': options?.isEnabled ?? false,
        'exactAlarm': true,
        'battery': true,
      };
    }
    if (defaultTargetPlatform != TargetPlatform.android) {
      return {'notifications': true, 'exactAlarm': true, 'battery': true};
    }
    return {
      'notifications': await Permission.notification.isGranted,
      'exactAlarm': await Permission.scheduleExactAlarm.isGranted,
      'battery': await Permission.ignoreBatteryOptimizations.isGranted,
    };
  }

  @override
  Future<void> request(String key) async {
    if (onIOS) {
      if (key == 'notifications') {
        await _iosNotifications?.requestPermissions(
            alert: true, badge: true, sound: true);
      }
      return;
    }
    switch (key) {
      case 'notifications':
        await Permission.notification.request();
      case 'exactAlarm':
        if (!await Permission.scheduleExactAlarm.isGranted) {
          await Permission.scheduleExactAlarm.request();
        }
        // Android 14+: showing the alarm over the lock screen.
        await FlutterLocalNotificationsPlugin()
            .resolvePlatformSpecificImplementation<
                AndroidFlutterLocalNotificationsPlugin>()
            ?.requestFullScreenIntentPermission();
      case 'battery':
        await Permission.ignoreBatteryOptimizations.request();
    }
  }

  @override
  Future<void> openAppSettings() => openAppSettingsPage();

  static const _autoStart = MethodChannel('readalarm/autostart');

  @override
  Future<AutoStartPage> openAutoStartSettings() async {
    try {
      // Answers once a screen has really shown, or none did.
      final opened =
          await _autoStart.invokeMapMethod<String, Object?>('open') ?? {};
      logEvent('Auto-start settings: ${opened['log']}');
      switch (opened['kind']) {
        case 'autostart':
          return AutoStartPage.autoStart;
        case 'battery':
          return AutoStartPage.battery;
        case 'manager':
          return AutoStartPage.phoneManager;
        case 'appinfo':
          return AutoStartPage.appInfo; // Already open.
      }
    } catch (e) {
      debugPrint('Opening auto-start settings failed: $e');
    }
    await openAppSettingsPage();
    return AutoStartPage.appInfo;
  }
}

/// permission_handler's top-level function, renamed to avoid the clash with
/// [PermissionService.openAppSettings].
Future<bool> openAppSettingsPage() => openAppSettings();

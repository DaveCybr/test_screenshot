import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:http/http.dart' as http;

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Firebase.initializeApp();
  runApp(MyApp());
}

class MyApp extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    return MaterialApp(title: 'Child App Demo', home: HomeScreen());
  }
}

class HomeScreen extends StatefulWidget {
  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  static const platform = MethodChannel(
    'com.example.couple_guard_child/native',
  );
  String deviceId = '';
  bool permissionGranted = false;

  @override
  void initState() {
    super.initState();
    _initialize();
  }

  Future<void> _initialize() async {
    await _initPermissions(); // ✅ check & request all needed permissions
    await _loadDeviceId();
    await _getFcmToken();
  }

  /// ✅ Check and request CAMERA + NOTIFICATION permission
  Future<void> _initPermissions() async {
    print('🔍 Checking permissions...');
    Map<Permission, PermissionStatus> statuses = await [
      Permission.camera,
      Permission.notification, // for Android 13+
      Permission.storage, // optional, for saving screenshots
    ].request();

    bool allGranted =
        statuses[Permission.camera]?.isGranted == true &&
        statuses[Permission.notification]?.isGranted == true &&
        statuses[Permission.storage]?.isGranted == true;

    if (allGranted) {
      print('✅ All permissions granted.');
    } else {
      print('⚠️ Some permissions denied.');
      // optional: show alert
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text('Please grant camera & notification permission.'),
          ),
        );
      }
    }
  }

  Future<void> _getFcmToken() async {
    try {
      final token = await FirebaseMessaging.instance.getToken();
      print('🔥 FCM Token: $token');
      final prefs = await SharedPreferences.getInstance();
      await prefs.setString('fcm_token', token ?? '');

      // update ke server
      if (token != null && deviceId.isNotEmpty) {
        await updateFcmToken(deviceId, token);
      }
    } catch (e) {
      print('Error getting FCM token: $e');
    }
  }

  Future<void> updateFcmToken(String deviceId, String fcmToken) async {
    final url = Uri.parse(
      'https://parentalcontrol.satelliteorbit.cloud/api/devices/update-fcm-token',
    );

    try {
      final response = await http.post(
        url,
        headers: {'Content-Type': 'application/json'},
        body: jsonEncode({'device_id': deviceId, 'fcm_token': fcmToken}),
      );

      if (response.statusCode == 200) {
        print('✅ FCM token updated successfully.');
      } else {
        print(
          '⚠️ Failed to update token: ${response.statusCode} => ${response.body}',
        );
      }
    } catch (e) {
      print('❌ Error updating token: $e');
    }
  }

  Future<void> _loadDeviceId() async {
    final prefs = await SharedPreferences.getInstance();
    String? id = prefs.getString('device_id');
    if (id == null) {
      id = 'AP3A.2409050152';
      await prefs.setString('device_id', id);
    }
    setState(() => deviceId = id!);

    // inform native about device id
    try {
      await platform.invokeMethod('setDeviceId', {'deviceId': deviceId});
    } catch (e) {
      print('Native channel error: $e');
    }

    // check native stored flag
    final res = await platform.invokeMethod('isProjectionActive');
    setState(() => permissionGranted = res == true);
  }

  Future<void> _requestProjection() async {
    try {
      final res = await platform.invokeMethod('requestProjection');
      setState(() => permissionGranted = res == true);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            permissionGranted
                ? 'Permission granted. Service started.'
                : 'Permission denied or failed',
          ),
        ),
      );
    } on PlatformException catch (e) {
      print('PlatformException: $e');
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text('Child App (Demo)')),
      body: Padding(
        padding: EdgeInsets.all(16),
        child: Column(
          children: [
            Text('Device ID: $deviceId'),
            SizedBox(height: 16),
            Text('Projection active: ${permissionGranted ? "Yes" : "No"}'),
            SizedBox(height: 24),
            ElevatedButton(
              onPressed: permissionGranted ? null : _requestProjection,
              child: Text('Enable Screen Capture (one-time)'),
            ),
            SizedBox(height: 12),
            ElevatedButton(
              onPressed: () async {
                try {
                  await platform.invokeMethod('takeScreenshotNow');
                  ScaffoldMessenger.of(context).showSnackBar(
                    SnackBar(content: Text('Triggered screenshot (native).')),
                  );
                } catch (e) {
                  print(e);
                }
              },
              child: Text('Trigger Screenshot (debug)'),
            ),
            SizedBox(height: 12),
            Text(
              'When parent sends FCM action=screen_capture, device will take screenshot and upload.',
            ),
          ],
        ),
      ),
    );
  }
}

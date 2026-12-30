import os
base = "android/app/src/main"
mf = base + "/AndroidManifest.xml"
s = open(mf).read()
perms = """
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
"""
services = """
        <service android:name=".OverlayService" android:exported="false" android:foregroundServiceType="mediaProjection" />
        <service android:name=".GameAccessibilityService" android:exported="true"
            android:label="WNT ai STUDIO AI Player"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data android:name="android.accessibilityservice" android:resource="@xml/wnt_accessibility" />
        </service>
"""
if "OverlayService" not in s:
    s = s.replace("</application>", services + "    </application>", 1)
    s = s.replace("</manifest>", perms + "</manifest>", 1)
if "MANAGE_EXTERNAL_STORAGE" not in s:
    extra = "".join('    <uses-permission android:name="android.permission.%s" />\n' % p for p in ("MANAGE_EXTERNAL_STORAGE", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "REQUEST_INSTALL_PACKAGES"))
    s = s.replace("</manifest>", extra + "</manifest>", 1)
    s = s.replace("<application", '<application android:requestLegacyExternalStorage="true"', 1)
if "<queries>" not in s:
    s = s.replace("</manifest>", '    <queries><intent><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent></queries>\n</manifest>', 1)
open(mf, "w").write(s)
os.makedirs(base + "/res/xml", exist_ok=True)
open(base + "/res/xml/file_paths.xml", "w").write('<?xml version="1.0" encoding="utf-8"?>\n<paths><root-path name="root" path="." /></paths>\n')
os.makedirs(base + "/res/xml", exist_ok=True)
os.makedirs(base + "/res/values", exist_ok=True)
open(base + "/res/xml/wnt_accessibility.xml", "w").write("""<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:canPerformGestures="true"
    android:canRetrieveWindowContent="true"
    android:notificationTimeout="100"
    android:description="@string/wnt_a11y_desc" />
""")
open(base + "/res/values/wnt_strings.xml", "w").write("""<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="wnt_a11y_desc">Lets the WNT ai STUDIO AI tap, swipe and type for the games and tasks you give it.</string>
</resources>
""")
import shutil
if os.path.exists("ReflexBot.java"):
    shutil.copy("ReflexBot.java", base + "/java/com/wntgamecheet/app/ReflexBot.java")
print("patched")

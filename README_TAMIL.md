# My Tamil Personal Assistant – Android Studio Project

## தற்போதைய MVP-இல் உள்ளவை
- தமிழ் Android முகப்புத் திரை
- வேலை / குறிப்பு / தேதி / நேரம் பதிவு
- ஒவ்வொரு வேலையிலும் Phone Call விருப்பத்தைத் தேர்வு செய்தல்
- Room local database
- Exact alarm அடிப்படையிலான reminder
- Notification
- Tamil Text-to-Speech service scaffold
- Phone call provider integration boundary

## முக்கியமான வரம்புகள்
1. இந்த project ஒரு ஆரம்ப MVP source scaffold. இதை production-ready APK என்று கருத வேண்டாம்.
2. Phone call checkbox UI மற்றும் gateway hook உள்ளது. உண்மையான தானியங்கி அழைப்பு இன்னும் இணைக்கப்படவில்லை. இலங்கைக்கு அழைப்புகளை ஆதரிக்கும் cloud calling provider, secure backend, verified destination number, user consent, billing மற்றும் provider credentials தேவை. API secret-ஐ Android app-இல் வைக்கக் கூடாது.
3. Google Drive backup இன்னும் இணைக்கப்படவில்லை. தற்போதைய தரவு Room database-இல் தொலைபேசியில் சேமிக்கப்படுகிறது. Drive OAuth/Google Drive API integration அடுத்த கட்டத்தில் சேர்க்கப்பட வேண்டும்.
4. Tamil TTS இயங்குவது Android சாதனத்தில் தமிழ் voice data நிறுவப்பட்டுள்ளதையும் சாதனத்தின் TTS engine ஆதரிப்பதையும் பொறுத்தது. தற்போதைய receiver notification காட்டுகிறது; scheduled alarm-இல் TTS service-ஐத் தொடங்குவது அடுத்த integration task.
5. Android 13+ notification permission மற்றும் Android exact alarm permission பயனரால் அனுமதிக்கப்பட வேண்டும். OEM battery restrictions reminder நேரத்தை பாதிக்கலாம்.

## Android Studio-வில் திறப்பது
1. ZIP-ஐ extract செய்யவும்.
2. Android Studio > Open > `MyTamilPersonalAssistant` folder.
3. Gradle sync முடியும் வரை காத்திருக்கவும்.
4. Android SDK 35 மற்றும் JDK 17 நிறுவப்பட்டிருக்க வேண்டும்.
5. USB debugging அல்லது emulator மூலம் Run செய்யவும்.

## APK உருவாக்குவது
Android Studio: Build > Build Bundle(s) / APK(s) > Build APK(s)

அல்லது terminal:
`./gradlew assembleDebug`

APK output:
`app/build/outputs/apk/debug/app-debug.apk`

## அடுத்த கட்டங்களில் முடிக்க வேண்டியவை
- Google Drive OAuth + backup/restore
- Tamil speech-to-text task parsing
- Alarm receiver-இல் TTS playback
- Reboot-க்கு பின் Room tasks-ஐ மீண்டும் schedule செய்தல்
- Cloud calling backend + provider integration
- Call consent, retry policy, call history, cost controls
- Device testing, permission flow, release signing

## பரிந்துரைக்கப்படும் பாதுகாப்பு
தானியங்கி அழைப்புகளை user தேர்ந்தெடுத்த வேலைகளுக்கு மட்டும் அனுப்பவும். முதலில் test number allow-list, தினசரி call limit, செலவு வரம்பு மற்றும் call log அமைக்கவும்.

# Okuma Yazma

Okuma yazmayı öğrenen yetişkinler için Türkçe Android uygulaması. 29 harf dersi ve tabela, alışveriş listesi, kısa mesaj için üç günlük okuma dersi içerir.

## Derleme

Android Studio’da proje klasörünü açın veya JDK 17 ya da üzeri ve Android 36 SDK kurulu bir PowerShell oturumunda çalıştırın.

```powershell
.\gradlew.bat :app:assembleDebug
```

Codex Cloud veya Linux terminalinde JDK 17 ya da üzeri ve Android SDK gerekir. `ANDROID_HOME` değişkenini SDK klasörüne ayarlayın. SDK komut satırı araçları kuruluysa eksik paketleri yükleyip test APK’sını derleyebilirsiniz.

```sh
sdkmanager "platforms;android-36" "build-tools;35.0.0"
./gradlew :app:assembleDebug
```

Test APK’sı `app/build/outputs/apk/debug/app-debug.apk` altında oluşur.

İmzalı sürüm için `OKUMA_RELEASE_STORE` değişkeninde keystore yolunu, `OKUMA_RELEASE_PASSWORD` değişkeninde parolasını sağlayın ve `:app:assembleRelease` çalıştırın. İmzalama anahtarının takma adı `okuma-yazma`. Bu bilgisayardaki anahtar ve Windows kullanıcı hesabına bağlı şifreli parola `%LOCALAPPDATA%\Android\Signing\OkumaYazma` altında saklanır. Sürüm güncellemeleri aynı anahtarla imzalanır.

## Ders içeriği

- `app/src/main/assets/lessons.tsv` harf, harf adı, örnek kelime, üç görsel seçenek ve isteğe bağlı cümleyi tanımlar. Harf alanları boş satırlar günlük okuma dersidir.
- `syllables.txt` aynı sıradaki örnek kelimelerin hecelerini, `prompts.tsv` sesli yönergeleri içerir.
- `voice/` APK’ya gömülen WAV dosyalarını içerir. Varsayılan sesler Türkçe eSpeak NG ile yerel olarak üretildi. Yeni kayıt eklerken dosya adını koruyun. Sesleri yeniden üretmek için `tools/Generate-LessonAudio.ps1 -Espeak <exe-yolu>` çalıştırılabilir.
- `pictures/` ders kartlarında kullanılan [Noto Emoji](https://github.com/googlefonts/noto-emoji) görsellerini ve lisansını içerir.

Dinleme etkinlikleri paketlenmiş sesleri kullanır. Cümle ekranı cihazdaki çevrimdışı Türkçe TTS sesini kullanabilir ve hazır kayda dönebilir. Mikrofon alıştırması yalnızca cihaz içi tanıma kullanır. Android 12 ve üzeri gerekir. Türkçe tanıma kullanılamıyorsa alıştırmaya ok tuşuyla devam edilebilir. Derslerin ilerlemesi cihazda saklanır.

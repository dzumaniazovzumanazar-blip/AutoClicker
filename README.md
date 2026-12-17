# Auto Clicker V4.1 — source patch

## V4.1 o'zgarishlari
- Control Editor fon rasmi `FIT_CENTER` bilan ko'rsatiladi; aspect ratio cho'zilmaydi.
- Editor markerlarini sudrash root oynasining ekrandagi boshlanish nuqtasini hisobga oladi.
- Android 13+ da SCREEN_OFF receiver `RECEIVER_NOT_EXPORTED` bilan ro'yxatdan o'tadi.
- Accessibility service receiver cleanup himoyalangan.
- Shizuku UserService bind xatosi bo'lsa, ulanish holati osilib qolmaydi.

## Muhim cheklov
Bu paket — tuzatilgan manba kodi. Bu muhitda Android SDK/NDK va Gradle o'rnatilmagan, shuning uchun APK yig'ilgani tasdiqlanmagan. Note 20 Ultra qurilmasida uinput, EVIOCGRAB va haqiqiy multitouch ham sinovdan o'tkazilmagan.

## Qurilma sinovidan oldin
Ushbu backend haqiqiy touchscreen event qurilmasini `EVIOCGRAB` bilan vaqtincha ushlab, uning hodisalarini alohida uinput qurilmasiga uzatadi. Agar Samsung/SELinux ruxsat bermasa yoki hodisalar to'g'ri uzatilmasa, ekran boshqaruvi buzilishi mumkin. Sinov paytida `event3` ga hech qachon yozmang; kod uni faqat o'qish/grab uchun ochadi. Birinchi tekshiruv Minecraft ichida emas, oddiy test ekranida va ekranni xavfsiz qayta boshqarish imkoniyati tayyor holda o'tkazilishi kerak.

## Build
GitHub Actions workflow `.github/workflows/build.yml` arm64 native backendni NDK bilan kompilyatsiya qilib, `gradle assembleDebug` bajaradi.

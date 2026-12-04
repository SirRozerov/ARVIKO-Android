# ARVIKO: se conservan las clases propias (motor, datos, app) para no romper Room ni la
# reflexión; R8 optimiza y reduce las bibliotecas (Compose, AndroidX), que traen sus propias reglas.
-keep class arviko.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn org.jetbrains.annotations.**

# TDLib (solo «ARVIKO + Telegram»): JNI llama a estas clases por nombre.
-keep class org.drinkless.tdlib.** { *; }

# SQLCipher (base cifrada, 0.14): JNI llama a estas clases por nombre.
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

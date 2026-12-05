# ARVIKO: se conservan las clases propias (motor, datos, app) para no romper Room ni la
# reflexión; R8 optimiza y reduce las bibliotecas (Compose, AndroidX), que traen sus propias reglas.
# Todo ARVIKO se conserva tal cual, MENOS la clave oficial (arviko.app.telegram.oficial): R8 la
# ofusca y la mezcla con el resto (capa 2, 4 dic 2026).
-keep class !arviko.app.telegram.oficial.**,arviko.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn org.jetbrains.annotations.**

# TDLib (solo «ARVIKO + Telegram»): JNI llama a estas clases por nombre.
-keep class org.drinkless.tdlib.** { *; }

# SQLCipher (base cifrada, 0.14): JNI llama a estas clases por nombre.
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

# Clave oficial, capa 3: la biblioteca nativa registra N.k por su nombre en JNI_OnLoad.
-keep class arviko.app.telegram.oficial.N { native <methods>; }

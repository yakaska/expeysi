# Дополнительные правила ProGuard/R8 для release-сборки.

# play-services-code-scanner 16.1.0 не содержит consumer-правил: R8 в full mode
# (по умолчанию с AGP 8) вырезает внутренние классы, и getClient падает
# (https://github.com/googlesamples/mlkit/issues/1018).
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_code_scanner.** { *; }

# Адаптер TLS для KitKat в Conscrypt ссылается на закрытый класс платформы.
# Приложение поддерживает API 26+ и использует Conscrypt для шифрования копий.
-dontwarn com.android.org.conscrypt.SSLParametersImpl

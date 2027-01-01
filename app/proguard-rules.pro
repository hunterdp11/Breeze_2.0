# NewPipeExtractor & Rhino JS engine (critical for YouTube n-sig & cipher deciphering)
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**

-keep class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**

# Google Protobuf / Jsoup used by NewPipeExtractor
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# Media3 / ExoPlayer + OkHttp DataSource
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Firebase Auth, Firestore & Google Credential Manager
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.libraries.identity.googleid.**

# Remove package structure from obfuscated code and redact source names.
# Retain mapping.txt privately for retracing release stack traces.
-repackageclasses 'b'
-renamesourcefileattribute SourceFile

# Strip Breeze diagnostics, including media titles, stream choices and URLs.
# Leave platform and third-party logging rules alone.
-maximumremovedandroidloglevel 6 class com.dpx.breeze.** { *; }

# Retain only the attribution fields and their holders. Names may still be obfuscated.
-keepclasseswithmembers,allowobfuscation class com.dpx.breeze.** {
    private static final java.lang.String BREEZE_AUTHORSHIP;
}

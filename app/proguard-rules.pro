# OFE TV ProGuard / R8 Keep Rules

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Room
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# Google Cast OptionsProvider (instantiated via reflection from AndroidManifest.xml)
-keep class com.ofetv.core.player.OfeCastOptionsProvider { *; }

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ofetv.**$$serializer { *; }
-keepclassmembers class com.ofetv.** {
    *** Companion;
}
-keepclasseswithmembers class com.ofetv.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# SMBJ & transitive mbassy (SMB2/SMB3 network DVR)
-dontwarn com.hierynomus.**
-dontwarn org.bouncycastle.**
-dontwarn javax.security.auth.**
-dontwarn javax.naming.**
-dontwarn javax.el.**
-dontwarn net.engio.mbassy.**
-keep class com.hierynomus.** { *; }

# PostHog Android SDK
-dontwarn com.posthog.**

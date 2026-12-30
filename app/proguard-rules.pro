# Neo Player — R8 / ProGuard rules.
#
# R8 is enabled for release builds (see app/build.gradle.kts). Everything below is here because a
# runtime library in the app looks classes up by name, or reads annotations/generic signatures that
# the shrinker would otherwise remove. Each block names the feature it protects so a future edit can
# tell whether a rule is still needed.

# ---------------------------------------------------------------------------------------------
# Generic reflection surface
# ---------------------------------------------------------------------------------------------
# Retrofit reads generic return types, Moshi reads @Json annotations, and kotlinx.serialization
# reads kotlin.Metadata. All three need these attributes kept.
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepattributes AnnotationDefault
-keepattributes *Annotation*


# ---------------------------------------------------------------------------------------------
# Moshi (Retrofit JSON converter)
# ---------------------------------------------------------------------------------------------
# Moshi ships its own consumer rules for its internals; these add what is specific to this app.
#
# Moshi resolves a generated adapter with
#   Class.forName("<pkg>.<Type>JsonAdapter")   // Types.generatedJsonAdapterName()
# and then calls getDeclaredConstructor(...) on it. The class name is a string, so R8 cannot see
# the reference: the adapters and their constructors must be kept explicitly.
#   ** matches across package separators; a single * would only match the default package.
-keep class **JsonAdapter { *; }
-keepclassmembers class **JsonAdapter {
    public <init>(...);
}

# Every network DTO in EnrichmentRepository is annotated @JsonClass(generateAdapter = true).
# Keeping the annotated classes also keeps their @Json field mappings intact.
-keep @com.squareup.moshi.JsonClass class * { *; }

# The app installs KotlinJsonAdapterFactory as a last-resort reflective adapter. If a DTO ever
# loses its @JsonClass annotation it still serialises through reflection, so annotations and the
# annotated members must survive.
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keep @com.squareup.moshi.JsonQualifier @interface *
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}

# ---------------------------------------------------------------------------------------------
# Retrofit service interfaces
# ---------------------------------------------------------------------------------------------
# Retrofit creates implementations with a dynamic proxy, so the interface methods and their
# annotations must survive. (Retrofit's own consumer rules cover most of this; these make the
# dependency explicit and cover our service interfaces by name.)
-keep,allowobfuscation interface com.neoplayer.app.data.media.LrcLibApi
-keep,allowobfuscation interface com.neoplayer.app.data.media.ITunesApi
-keep,allowobfuscation interface com.neoplayer.app.data.media.DeezerApi
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# ---------------------------------------------------------------------------------------------
# Room
# ---------------------------------------------------------------------------------------------
# Room generates the DAO/database implementations at compile time and ships consumer rules for
# them. The @Entity/@Dao classes themselves are referenced by the generated code, but keeping the
# entity fields also protects the kotlinx.serialization export path.
-keep class com.neoplayer.app.data.local.** { *; }
-dontwarn androidx.room.paging.**

# ---------------------------------------------------------------------------------------------
# jaudiotagger — ID3 frame bodies are instantiated by name
# ---------------------------------------------------------------------------------------------
# AbstractID3v2Frame and ID3v22Frame build the class name at runtime:
#   Class.forName("org.jaudiotagger.tag.id3.framebody.FrameBody" + identifier).newInstance()
# Without these rules every ID3v2.3/2.4 frame body fails to load, so tag read/write on MP3 files
# silently falls back to "unsupported frame".
-keep class org.jaudiotagger.tag.id3.framebody.** { *; }
-keepclassmembers class org.jaudiotagger.tag.id3.framebody.** {
    public <init>(...);
}
-keep class org.jaudiotagger.tag.id3.ID3v22Frame
-keep class org.jaudiotagger.tag.id3.AbstractID3v2Frame
-keep class org.jaudiotagger.audio.** { *; }
-keep class org.jaudiotagger.tag.** { *; }
-keep class org.jaudiotagger.utils.** { *; }
# jaudiotagger references java.util.logging, which Android provides only a stub for.
-dontwarn java.util.logging.**
-dontwarn javax.imageio.**
-dontwarn org.jaudiotagger.**

# ---------------------------------------------------------------------------------------------
# kotlinx.serialization
# ---------------------------------------------------------------------------------------------
# The official rules from the library (rules/common.pro, Kotlin/kotlinx.serialization), kept
# verbatim so an upgrade of the library can be diffed against its published guidance.
#
# Only the @Serializable model classes are actually serialised by this app: TrackEntity,
# AlbumEntity, ArtistEntity, PlaylistEntity (library export) and the NeoRoute sealed subclasses
# (navigation state). The rules below cover all of them generically.

# Keep the `Companion` object field of serializable classes.
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    static ** Companion;
}

# Keep names for a named companion object from obfuscation.
-if @kotlinx.serialization.internal.NamedCompanion class *
-keepclassmembers class * {
    static <1> *;
}

# Keep `serializer()` on companion objects (both default and named).
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep `INSTANCE.serializer()` of serializable objects.
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# @Serializable and @Polymorphic are read at runtime for polymorphic serialization.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-dontnote kotlinx.serialization.**
-dontwarn kotlinx.serialization.internal.ClassValueReferences

# ProGuard optimisation can generate incorrect bytecode for the descriptor field.
-keepclassmembers public class **$$serializer {
    private ** descriptor;
}

# ---------------------------------------------------------------------------------------------
# Coroutines / OkHttp / Media3 noise
# ---------------------------------------------------------------------------------------------
-dontwarn kotlinx.coroutines.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# ---------------------------------------------------------------------------------------------
# Debugging
# ---------------------------------------------------------------------------------------------
# Keep line numbers so release crash reports remain readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Only code that nothing uses is left out, to keep the download small. Names stay as they are.
-dontobfuscate
-dontoptimize
-keepattributes *

# The app itself, and libraries that find their own classes by name
-keep class com.elajazz.nightlisten.** { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.tom_roush.** { *; }
-keep class org.jsoup.** { *; }
-keep class org.apache.commons.compress.archivers.tar.** { *; }
-keep class org.apache.commons.compress.compressors.bzip2.** { *; }

# PdfBox opens protected books with it, by name. The newest ciphers in it are not for books.
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.** { *; }
-keep class org.bouncycastle.jcajce.provider.keystore.** { *; }

# Parts of the libraries that Android does not have, and that are never reached there
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn javax.naming.**
-dontwarn jdk.dynalink.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
-dontwarn com.gemalto.jp2.**
-dontwarn com.google.re2j.**

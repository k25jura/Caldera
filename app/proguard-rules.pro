# Libraries ship their own rules (Room, WorkManager, kotlinx.serialization, OkHttp, ML Kit).
# Stack traces from the phone stay readable with line numbers.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ML Kit builds its components from class names listed in the manifest, through their empty
# constructors. R8's full mode keeps the names but drops those constructors, and the QR scanner
# then crashes as it opens.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

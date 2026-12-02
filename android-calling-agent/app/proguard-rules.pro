# KeyDhan Calling Agent - ProGuard/R8 rules
# Keep this file conservative until release builds and reflection-based
# integrations are added and tested.

# Preserve source file and line information for readable crash reports.
-keepattributes SourceFile,LineNumberTable

# Retain Kotlin metadata used by reflection and Kotlin-aware libraries.
-keep class kotlin.Metadata { *; }

# Do not add broad keep rules for the whole application. Add narrowly
# scoped rules only when a release build demonstrates they are required.

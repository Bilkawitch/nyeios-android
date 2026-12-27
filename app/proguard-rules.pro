# Tink (via EncryptedSharedPreferences) references ErrorProne annotations absent from the dex.
-dontwarn com.google.errorprone.annotations.**

# Gson: generic signatures of anonymous TypeToken subclasses (List<CurriculumTerm>, ...)
# must survive R8 Full Mode, otherwise Gson sees erased types.
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# Gson reflective DTOs persisted as JSON: week/curriculum/feed caches, ChangesStore
# snapshots, notes, reminders, downloads registry, score-history points, flow caches.
# Field/enum-constant names are the wire format; they must not be obfuscated or shrunk.
-keepclassmembers class ru.nya.nyeios.data.model.** { *; }
-keepclassmembers class ru.nya.nyeios.data.changes.** { *; }
-keepclassmembers class ru.nya.nyeios.data.notes.** { *; }
-keepclassmembers class ru.nya.nyeios.data.reminders.** { *; }
-keepclassmembers class ru.nya.nyeios.data.history.** { *; }
-keepclassmembers class ru.nya.nyeios.data.download.** { *; }
-keepclassmembers class ru.nya.nyeios.data.update.** { *; }
-keepclassmembers class ru.nya.nyeios.data.repository.** { *; }
-keepclassmembers class ru.nya.nyeios.data.autoupdate.** { *; }
-keepclassmembers class ru.nya.nyeios.data.share.** { *; }
-keepclassmembers class ru.nya.nyeios.data.export.** { *; }
-keepclassmembers enum * { *; }

# Room, WorkManager, Glance and AndroidX ship their own consumer keep rules, and Ledgerly uses
# no reflection-based serialization (backups use org.json from the platform), so no extra keeps
# are needed. Verify with a release build on a device after any dependency change.

# Readable stack traces in Play Console vitals (upload the mapping file with each release).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Room and Kotlin metadata classes intact
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <methods>;
}
-dontwarn org.json.**

README.md - 247post
Structured GitHub README for Gradle Android project
247post
A modern Android application built with Kotlin and Gradle.
Project Overview
247post is an Android application designed for efficient content management and posting. Built using modern Android development best practices, it leverages Kotlin and Gradle build systems.
Requirements
 * Android Studio: Hedgehog or newer / Android Studio Jellyfish / Koala
 * Gradle: 8.x or higher
 * Kotlin: 1.9.x or higher
 * Minimum SDK: API 24 (Android 7.0)
 * Target SDK: API 34 (Android 14)
Setup Instructions
 * Clone the repository:
git clone https://github.com/level70/247post.git
cd 247post

 * Open in Android Studio:
   * Launch Android Studio.
   * Select Open an Existing Project and choose the cloned repository directory.
   * Wait for Gradle sync to complete.
 * Build the Project:
./gradlew build

Basic Usage
 * Running on Emulator/Device: Connect a physical device with USB debugging enabled or start an Android Virtual Device (AVD) from Android Studio, then click the Run button (Shift + F10).
 * Project Structure:
   * app/: Main application module containing source code, layouts, and resources.
   * build.gradle.kts: Project-level Gradle build configuration.
   * settings.gradle.kts: Gradle settings and module inclusions.

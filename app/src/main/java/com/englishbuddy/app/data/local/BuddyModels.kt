package com.englishbuddy.app.data.local

enum class BuddyGender(val defaultBuddyName: String, val displayLabel: String) {
    FEMALE(defaultBuddyName = "Maya", displayLabel = "Female (Maya)"),
    MALE(defaultBuddyName = "Leo", displayLabel = "Male (Leo)")
}

enum class LearnerProfileMode(val displayLabel: String, val promptCode: String) {
    ADULT(displayLabel = "Adult Mode (Natural & Idiomatic)", promptCode = "ADULT_MODE"),
    KIDS(displayLabel = "Kids Mode (Simple & Safe)", promptCode = "KIDS_MODE")
}

# Gotcha Clone

A simple Android application that clones the experience of a "Gotcha" (Gacha) system, specifically a random finger picker. This project demonstrates custom view drawing, touch event handling, and complex animations in Android.

## How It Works

The application functions as a random selector (Finger Picker) through the following phases:

1.  **Tracking**: Users place their fingers on the screen. Each finger is assigned a uniquely colored circle. The current finger count is displayed in the center with a "heartbeat" animation.
2.  **Countdown**: When at least two fingers are detected and held steady, a hidden 3-second countdown begins.
3.  **Blinking**: After the countdown, all circles blink rapidly for 1.2 seconds to build suspense.
4.  **Reveal**: A winner is chosen randomly. The winner's circle expands, while the other circles fade out and disappear.
5.  **Reset**: If any finger is lifted or a new one is added during the countdown or reveal phases, the game resets to the tracking state.

## Features

- **Multi-touch Support**: Handles up to 10 simultaneous touch points.
- **Dynamic Animations**: Uses `ValueAnimator` for spawning, blinking, and reveal effects.
- **Custom Graphics**: Implementation of `onDraw` with `RadialGradient` for glowing neon effects.
- **Edge-to-Edge UI**: Utilizes the full screen for an immersive experience.

## Tech Stack

- **Language**: Java 17
- **Minimum SDK**: Android 15 (API 36)
- **Target SDK**: Android 16 (API 37)
- **Libraries**:
    - AndroidX AppCompat & Core KTX
    - Material Components

## Getting Started

### Prerequisites

- Android Studio Meerkat | 2024.3.1 or newer
- JDK 17

### Building the Project

1. Clone the repository:
   ```bash
   git clone https://github.com/yourusername/gotcha-clone.git
   ```
2. Open the project in Android Studio.
3. Sync the project with Gradle files.
4. Click **Run** to deploy to an emulator or physical device.

## License

This project is for educational purposes.

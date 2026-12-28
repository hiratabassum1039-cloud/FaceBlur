# FaceBlur – AI-Powered Face Blurring Android App

FaceBlur is an Android application developed to help users protect privacy by detecting and blurring faces in images and videos. It combines automatic face detection with manual selection and multiple blur effects, allowing users to control how their media is edited.

## Key Features

- **Image Import:** Select images from the device gallery.
- **Video Import:** Import videos for face detection and editing.
- **Automatic Face Detection:** Detect faces using Google ML Kit.
- **Manual Face Selection:** Manually select or mark areas for blurring.
- **Multiple Blur Effects:** Choose from Gaussian, Mosaic, Colour and Background Blur.
- **Image Export:** Save edited images in JPEG and PNG formats.
- **Video Processing:** Apply face-blurring effects to videos.
- **Preview:** Review edited media before exporting.
- **Recent Projects:** Search, filter, share and delete recent edits.
- **Settings:** Manage application preferences.
- **Premium Interface:** Includes a premium screen and billing integration interfaces.



## Application Screenshots

### 1. Home Screen
The main screen of the Face Blur application.

![Home Screen](FaceBlur-Screenshots/home.png)

### 2. Image Import
Import an image from the device gallery.

![Image Import](FaceBlur-Screenshots/image-import.png)

### 3. Face Detection
Automatic face detection using ML Kit.

![Face Detection](FaceBlur-Screenshots/face-detection.png)

### 4. Blur Editor
Apply different blur effects to detected faces.

![Blur Editor](FaceBlur-Screenshots/blur-editor.png)

### 5. Video Analysis
Analyze videos to detect faces.

![Analyzing Video](FaceBlur-Screenshots/analyzing-video.png)

### 6. Video Editing
Apply face blur effects to videos.

![Video Editing](FaceBlur-Screenshots/video-editing.png)

### 7. Export Result
Preview and save the edited media.

![Export Result](FaceBlur-Screenshots/export-result.png)
## Technology Stack

| Technology | Purpose |
|---|---|
| Kotlin | Android application development |
| XML | User interface development |
| Android Studio | Development environment |
| Google ML Kit | Face detection |
| ViewBinding | UI component handling |
| Navigation Component | Screen navigation |
| Gradle | Build automation |

## Application Workflow

1. Import an image or video from the device.
2. Detect faces automatically using ML Kit.
3. Select detected faces or mark areas manually.
4. Choose a suitable blur effect.
5. Preview the edited media.
6. Export and save the final result.

## Project Structure

```text
FaceBlur/
├── app/
│   └── src/
│       └── main/
│           ├── java/
│           └── res/
├── docs/
│   └── figma-reference/
├── gradle/
├── screenshots/
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

## Design Reference

The application's interface was designed in Figma. The project also includes exported design assets, screen documentation, design system references and navigation details.

## Getting Started

### Prerequisites
- Android Studio
- Android SDK
- JDK compatible with the project Gradle configuration
- Android device or emulator (Android 7.0 / API 24 or above)

### Installation

1. Clone the repository:

   ```bash
   git clone https://github.com/hiratabassum1039-cloud/FaceBlur.git
   ```

2. Open the project in Android Studio.
3. Allow Gradle synchronization to complete.
4. Connect an Android device or start an emulator.
5. Run the application.

## Developer

**Hira Tabassum**

BSCS Student | Android App Developer

GitHub: [hiratabassum1039-cloud](https://github.com/hiratabassum1039-cloud)

Project Repository: [FaceBlur](https://github.com/hiratabassum1039-cloud/FaceBlur)

---

*Developed as an Android application development project.*

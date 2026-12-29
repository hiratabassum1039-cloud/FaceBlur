# FaceBlur – AI-Powered Face Blurring Android Application

## Project Overview

FaceBlur is an Android application developed to help users protect personal privacy by detecting and blurring faces in images and videos. The application uses Google ML Kit Face Detection to identify faces and provides automatic and manual selection options for controlled editing.

Users can choose specific faces, apply different blur effects, preview the results, and export the processed media directly from their devices.

## Problem Statement

Sharing images and videos online can unintentionally expose the identities of people appearing in the content. Manually hiding faces using conventional editing applications can be time-consuming, especially when multiple people appear in the same image or video.

Many editing workflows also lack a straightforward way to select individual faces and apply privacy-focused effects.

## Proposed Solution

FaceBlur provides a mobile-based solution that combines automatic face detection with flexible editing controls.

Using Google ML Kit, the application identifies faces in images and video content. Users can select detected faces or manually mark areas for blurring, choose from multiple blur effects, and export the edited media.

## Key Features

### Image Processing

- Import images from the device gallery.
- Automatic face detection using Google ML Kit.
- Select individual detected faces for blurring.
- Manually select additional areas when needed.
- Apply Gaussian, Mosaic, Colour, and Background Blur effects.
- Preview edited images before exporting.
- Export images in JPEG and PNG formats.

### Video Processing

- Import videos from the device.
- Analyze video content for face detection.
- Apply face-blurring effects to video content.
- Preview processed videos.
- Export edited video files.
- Preserve original audio during video processing.

### Additional Features

- Recent projects with search and filtering.
- Preview previously processed media.
- Share and delete recent projects.
- Persistent application settings.
- Premium interface and billing integration interfaces.

## How Does FaceBlur Solve the Problem?

FaceBlur makes face anonymization more convenient through the following functionality:

1. **Automated Face Detection:** Identifies faces without requiring users to locate each face manually.
2. **Selective Face Blurring:** Allows users to choose specific faces instead of blurring the entire image.
3. **Manual Selection:** Provides additional control when automatic detection does not cover the required area.
4. **Multiple Blur Effects:** Offers different visual effects for concealing identities.
5. **Preview and Export:** Allows users to review edited media before saving the final result.

## Application Workflow

### Image Processing Workflow

1. Import an image from the device gallery.
2. Detect faces automatically using ML Kit.
3. Select the faces that need to be blurred.
4. Use manual selection if additional areas require editing.
5. Choose the desired blur effect.
6. Preview and export the edited image.

### Video Processing Workflow

1. Import a video from the device.
2. Analyze the video content.
3. Detect faces in the video.
4. Apply the required face-blurring effects.
5. Preview the processed video.
6. Export the final video.

## Technology Stack

| Technology                   | Purpose                         |
| ---------------------------- | ------------------------------- |
| Kotlin                       | Android application development |
| XML                          | User interface layouts          |
| Android Studio               | Development environment         |
| Google ML Kit Face Detection | Automatic face detection        |
| View Binding                 | Accessing UI components         |
| Android Navigation Component | Screen navigation               |
| Android Media APIs           | Image and video processing      |
| Gradle                       | Build and dependency management |

## Application Screenshots

The following screenshots demonstrate the application's interface, image and video processing workflows, and additional functionality.

### 1. Home Screen

The main screen provides access to the application's image and video processing features.

\<p align="center">   \<img src="screenshots/home.png" alt="FaceBlur Home Screen" width="300"> \</p>

### 2. Image Import

Users can select an image from their device gallery to begin editing.

\<p align="center">   \<img src="screenshots/image-import.png" alt="Image Import" width="300"> \</p>

### 3. Detecting Faces in an Image

The application analyzes the selected image and identifies faces automatically.

\<p align="center">   \<img src="screenshots/image-detecting-faces.png" alt="Image Face Detection" width="300"> \</p>

### 4. Select Faces

Users can select individual detected faces for anonymization.

\<p align="center">   \<img src="screenshots/image-select-faces.png" alt="Image Face Selection" width="300"> \</p>

### 5. Manual Face Selection

Manual selection provides additional control over the areas that need to be blurred.

\<p align="center">   \<img src="screenshots/image-manual-selection.png" alt="Manual Face Selection" width="300"> \</p>

### 6. Image Editor

Users can choose and apply different blur effects to selected areas.

\<p align="center">   \<img src="screenshots/image-editor.png" alt="Image Editor" width="300"> \</p>

### 7. Image Export

The export screen provides options for saving the edited image.

\<p align="center">
&#x20; \<img src="screenshots/image-export.png" alt="Image Export" width="300">
\</p>

### 8. Image Export Result

Preview of the final processed image.

\<p align="center">   \<img src="screenshots/image-export-result.png" alt="Image Export Result" width="300"> \</p>

### 9. Video Import

Users can select a video from their device for processing.

\<p align="center">
&#x20; \<img src="screenshots/video-import.png" alt="Video Import" width="300">
\</p>

### 10. Video Analysis

The application analyzes the selected video before processing.

\<p align="center">
&#x20; \<img src="screenshots/analyzing-video.png" alt="Analyzing Video" width="300">
\</p>

### 11. Detecting Faces in a Video

The application detects faces in the video content for further processing.

\<p align="center">
&#x20; \<img src="screenshots/video-detecting-faces.png" alt="Video Face Detection" width="300">
\</p>

### 12. Video Editor

Users can configure face-blurring effects for video content.

\<p align="center">   \<img src="screenshots/video-editor.png" alt="Video Editor" width="300"> \</p>

### 13. Video Export

The processed video can be exported from the application.

\<p align="center">   \<img src="screenshots/video-export.png" alt="Video Export" width="300"> \</p>

### 14. Video Export Result

Preview of the final processed video.

\<p align="center">   \<img src="screenshots/video-export-result.png" alt="Video Export Result" width="300"> \</p>

### 15. Recent Projects

Users can access, search, filter, preview, share, and delete previously processed media.

\<p align="center">
&#x20; \<img src="screenshots/recents.png" alt="Recent Projects" width="300">
\</p>

### 16. Settings

The settings screen provides access to application preferences.

\<p align="center">
&#x20; \<img src="screenshots/settings.png" alt="Application Settings" width="300">
\</p>

### 17. Premium

The premium screen presents the application's premium interface and billing integration.

\<p align="center">
&#x20; \<img src="screenshots/premium.png" alt="Premium Screen" width="300">
\</p>

## Project Architecture

The application is organized into an Android application module with dedicated components for user interface, navigation, face detection, media processing, and application settings.

- **UI Layer:** XML layouts and Android fragments.
- **Navigation Layer:** Android Navigation Component for screen transitions.
- **Detection Layer:** Google ML Kit integration for face detection.
- **Media Processing Layer:** Image and video processing, editing, and export.
- **State Management:** Navigation-scoped state and persistent application preferences.

## Installation and Setup

### Prerequisites

- Android Studio
- Android SDK
- JDK compatible with the project Gradle configuration
- Android device or emulator

### Steps

1. Clone the repository:

   ```bash
   git clone https://github.com/hiratabassum1039-cloud/FaceBlur.git
   ```

2. Open the cloned project in Android Studio.

3. Allow Gradle to sync and download the required dependencies.

4. Connect an Android device or start an emulator.

5. Build and run the application.

**Minimum Android Version:** Android 7.0 (API 24)

## Developer

**Hira Tabassum**

BS Computer Science Student | Android Application Developer

[GitHub Profile](https://github.com/hiratabassum1039-cloud)

[FaceBlur Repository](https://github.com/hiratabassum1039-cloud/FaceBlur)

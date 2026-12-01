package com.example.voiceassistant.app;

import javafx.application.Application;

/**
 * Plain entry point. Starting JavaFX from a class that does not extend Application
 * avoids the "JavaFX runtime components are missing" error when running from VS Code.
 */
public final class Launcher {

    private Launcher() {}

    public static void main(String[] args) {
        Application.launch(MainApp.class, args);
    }
}

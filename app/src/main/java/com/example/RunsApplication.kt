package com.example

import android.app.Application
import com.example.data.RunsRepository
import com.example.data.cloud.RunsCloudRepository
import com.example.data.local.RunsDatabase
import com.example.data.local.RunsPreferences
import com.example.mcp.CoachToolDispatcher
import com.example.mcp.McpClient
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth

class RunsApplication : Application() {
    lateinit var database: RunsDatabase
        private set
    lateinit var preferences: RunsPreferences
        private set
    lateinit var cloudRepository: RunsCloudRepository
        private set
    lateinit var repository: RunsRepository
        private set
    lateinit var mcpClient: McpClient
        private set
    lateinit var coachToolDispatcher: CoachToolDispatcher
        private set

    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        database = RunsDatabase.getInstance(this)
        preferences = RunsPreferences(this)
        cloudRepository = RunsCloudRepository(this, Firebase.auth)
        repository = RunsRepository(database, preferences, cloudRepository)
        mcpClient = McpClient()
        coachToolDispatcher = CoachToolDispatcher(repository)
    }
}

package com.example

import android.app.Application
import com.example.data.RunsRepository
import com.example.data.local.RunsDatabase
import com.example.data.local.RunsPreferences
import com.example.mcp.CoachToolDispatcher
import com.example.mcp.McpClient

class RunsApplication : Application() {
    lateinit var database: RunsDatabase
        private set
    lateinit var preferences: RunsPreferences
        private set
    lateinit var repository: RunsRepository
        private set
    lateinit var mcpClient: McpClient
        private set
    lateinit var coachToolDispatcher: CoachToolDispatcher
        private set

    override fun onCreate() {
        super.onCreate()
        database = RunsDatabase.getInstance(this)
        preferences = RunsPreferences(this)
        repository = RunsRepository(database, preferences)
        mcpClient = McpClient()
        coachToolDispatcher = CoachToolDispatcher(repository)
    }
}

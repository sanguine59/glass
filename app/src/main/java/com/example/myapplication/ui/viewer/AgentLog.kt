package com.example.myapplication.ui.viewer

data class AgentLogEntry(
    val kind: Kind,
    val text: String,
    val time: Long = System.currentTimeMillis(),
) {
    enum class Kind { USER, INFO, TOOL, AGENT, ERROR }
}

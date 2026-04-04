package com.example.agreewise.ml

object ScoreCalculator {

    fun calculateScore(text: String): Int {
        var score = 0
        val textToScan = text.lowercase()

        // Create a list of keywords sorted by length (descending) 
        // to match longer phrases first and avoid double-counting substrings.
        val sortedKeywords = KeywordDatabase.keywordWeights.keys.sortedByDescending { it.length }
        
        // Keep track of which parts of the text have already contributed to the score
        val processedIndices = mutableSetOf<Int>()

        for (keyword in sortedKeywords) {
            val weight = KeywordDatabase.keywordWeights[keyword] ?: 0
            
            // Find all occurrences of the keyword
            var index = textToScan.indexOf(keyword)
            while (index != -1) {
                // Check if any character in this match has already been processed
                val alreadyProcessed = (index until index + keyword.length).any { it in processedIndices }
                
                if (!alreadyProcessed) {
                    score += weight
                    // Mark these characters as processed
                    for (i in index until index + keyword.length) {
                        processedIndices.add(i)
                    }
                }
                
                // Look for the next occurrence
                index = textToScan.indexOf(keyword, index + 1)
            }
        }

        // Cap the score at 100 for the UI
        return score.coerceAtMost(100)
    }
}
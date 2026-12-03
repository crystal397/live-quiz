package com.livequiz.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class QuizOption {

    @Column(nullable = false, length = 100)
    private String label;

    @Column(nullable = false)
    private boolean correct;

    protected QuizOption() {
    }

    public QuizOption(String label, boolean correct) {
        this.label = label;
        this.correct = correct;
    }

    public String getLabel() { return label; }
    public boolean isCorrect() { return correct; }
}

package com.livequiz.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quiz_question")
public class QuizQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "quiz_id", nullable = false)
    private Long quizId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionType type;

    @Column(nullable = false, length = 300)
    private String title;

    /** 제한시간(초). */
    @Column(name = "time_limit", nullable = false)
    private int timeLimit;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "quiz_option", joinColumns = @JoinColumn(name = "question_id"))
    @OrderColumn(name = "sort_order")
    private List<QuizOption> options = new ArrayList<>();

    protected QuizQuestion() {
    }

    public QuizQuestion(Long quizId, int sortOrder) {
        this.quizId = quizId;
        this.sortOrder = sortOrder;
    }

    public boolean isCorrect(int optionIndex) {
        return optionIndex >= 0 && optionIndex < options.size() && options.get(optionIndex).isCorrect();
    }

    public List<Integer> correctIndexes() {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).isCorrect()) {
                result.add(i);
            }
        }
        return result;
    }

    public Long getId() { return id; }
    public Long getQuizId() { return quizId; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public QuestionType getType() { return type; }
    public void setType(QuestionType type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public int getTimeLimit() { return timeLimit; }
    public void setTimeLimit(int timeLimit) { this.timeLimit = timeLimit; }
    public List<QuizOption> getOptions() { return options; }
    public void setOptions(List<QuizOption> options) {
        this.options.clear();
        this.options.addAll(options);
    }
}

package com.livequiz.domain;

/** 게임 진행 단계. 진행자가 "다음"을 누를 때마다 넘어간다 (QUESTION → REVEAL 은 시간이 다 되면 자동). */
public enum Phase {
    /** 참가자 입장 중. 큰 화면에 QR 과 닉네임. */
    LOBBY,
    /** 문제 진행 중. opensAt 전에는 준비 카운트다운, closesAt 이 지나면 자동으로 REVEAL. */
    QUESTION,
    /** 정답과 보기별 선택 수 공개. */
    REVEAL,
    /** 중간 순위 (상위 5명). */
    LEADERBOARD,
    /** 최종 시상대. */
    FINISHED
}

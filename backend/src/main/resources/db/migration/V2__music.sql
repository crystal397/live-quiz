-- 장면별 배경 음악 파일 (비어 있으면 기본 곡을 튼다)
ALTER TABLE quiz ADD COLUMN music_lobby VARCHAR(100);
ALTER TABLE quiz ADD COLUMN music_question VARCHAR(100);
ALTER TABLE quiz ADD COLUMN music_podium VARCHAR(100);

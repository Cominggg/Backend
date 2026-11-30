-- setlist.fm API Terms §3(데이터 사본 보관 금지)에 따라 BE는 요청 시 setlist.fm을 조회하고(Backend#151),
-- Data는 공연↔setlist_fm_id 매핑만 저장한다(Data#96, 2026-11-26 배포). 더 이상 쓰지 않는 트랙 테이블과 저작자 표시 URL을 지운다.
DROP TABLE setlist_track;
ALTER TABLE setlist DROP COLUMN attribution_url;

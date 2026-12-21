-- 공연 상세 이미지 기능 제거(Specification#5, Backend#161·Data#97 배포)로 읽기·쓰기가 모두 없어진 테이블을 지운다.
-- FK concert_image_concert_id_fkey는 테이블과 함께 삭제된다.
DROP TABLE concert_image;

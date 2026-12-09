-- 이미지 스토리지 Run 2: 프로필 사진 URL과 업로드가 연결된 대상(프로필·게시글·공지·공연 포스터)을 기록한다.
ALTER TABLE "user" ADD COLUMN profile_image_url text;

ALTER TABLE image_upload ADD COLUMN target_type varchar(20);
ALTER TABLE image_upload ADD COLUMN target_id bigint;

CREATE INDEX idx_image_upload_target ON image_upload (target_type, target_id);

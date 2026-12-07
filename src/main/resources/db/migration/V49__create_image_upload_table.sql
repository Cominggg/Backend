-- R2 이미지 업로드 기록. 24시간 안에 도메인에 연결(ATTACHED)되지 않으면 매시 정리 배치가 객체와 함께 삭제한다.
CREATE TABLE image_upload (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id bigint NOT NULL,
  purpose varchar(20) NOT NULL,
  object_key varchar(255) NOT NULL UNIQUE,
  content_type varchar(20) NOT NULL,
  size_bytes bigint,
  status varchar(20) NOT NULL,
  created_at timestamp NOT NULL,
  completed_at timestamp,
  attached_at timestamp
);

CREATE INDEX idx_image_upload_status_created_at ON image_upload (status, created_at);
CREATE INDEX idx_image_upload_user_created_at ON image_upload (user_id, created_at);

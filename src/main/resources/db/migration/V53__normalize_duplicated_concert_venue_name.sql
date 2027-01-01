-- KOPIS가 "공연장명 (같은 공연장명)"으로 내려준 중복 표기를 앞쪽 하나로 정리한다. 닫는 괄호 앞 공백 1칸까지 허용한다.
UPDATE concert
SET venue_name = regexp_replace(venue_name, '^(.+) \(\1 ?\)$', '\1')
WHERE venue_name ~ '^(.+) \(\1 ?\)$';

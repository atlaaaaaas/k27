# k27 (1.8.9 / Legacy Fabric)

## jar 빌드
- 로컬: JDK 17 + Gradle 8.x 설치 후 `gradle build` → `build/libs/k27-0.1.0.jar` ( `-sources` 가 붙지 않은 파일 )
- GitHub: 이 폴더를 repo 에 push 하면 Actions(`build`) 가 jar 를 만들어 Artifacts 로 올려줌

## 설치
Legacy Fabric 로더(1.8.9) 프로필의 `mods/` 에 k27 jar 를 넣기. (Fabric API 불필요)

## 사용
- 게임 중 오른쪽 Shift: 에디터 / ESC: 닫기
- 표시되는 건 서버가 인정한 힛만. 크리티컬로 때린 힛은 Crit color 로 표시
- 설정 파일: config/k27.json

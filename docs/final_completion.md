# 네트워크 대전 과제 완료 기록

이 문서의 커밋과 증빙 경로는 기존 주차별 과제 기준입니다. 새 대전 메뉴와 연출, 제출 파일은 [ORBIT DROP 안내](arcade.md)를 참고하세요.

2026년 12월 15일 기준으로 11~15주차 기능을 통합했다. Windows에서 실제 TCP 서버와 Swing 창 두 개를 사용해 세 판을 끝냈고 두 차례 재대결과 전적 누적을 확인했다. [통합 테스트 11개](week14_15_report.md)는 모두 로컬에서 통과했다. 두 PC의 LAN 접속과 외부 카메라 촬영은 미실행이다.

## 작업 기준

| 범위 | 기준과 근거 |
| --- | --- |
| 11주차 | `38b8a98`에 서버 입장과 기본 화면이 합쳐졌다. 현재 버전의 대기·닉네임·제3 사용자 확인은 Week11Test 로그와 BoardSyncTest, BoardSyncGuiTest를 사용했다. |
| 12주차 | [PR #6](https://github.com/guieuna3-lab/networkProgramming_tetris/pull/6) 게임 로직과 [PR #7](https://github.com/guieuna3-lab/networkProgramming_tetris/pull/7) 판 동기화 병합 기준은 `1c78164`다. Week12Test 5.1·5.2와 양방향 소켓·화면 검증을 통과했다. [당시 기록](week12_server_notes.md)은 보존했다. |
| 13주차 | 임수민의 [PR #8](https://github.com/guieuna3-lab/networkProgramming_tetris/pull/8) 원본 `1f47869`과 CI를 확인하고 `fce39de`로 병합했다. 네트워크 중계, NEXT, 상단 초과를 연결한 제출 기준은 `53294f561f12f1980e04c915940b9e8d4ddf8f61`이다. Week13Test, AttackChatTest, AttackGuiTest가 통과했다. |
| 14·15주차 | 구현과 회귀 검사 기준은 `4ab07732291e2f50ed73bdd943ea89cd31b51cc9`다. GameRoom의 한 판 단위 판정, GameClient 종료 처리, GameFrame의 재대결·전적·다음 블록 미리보기를 MatchTest와 MatchGuiTest로 확인했다. |

README와 보고서를 포함한 제출 ZIP별 Git 기준은 각 파일의 `SUBMISSION.txt`를 확인한다. 원격 반영 기록과 해시는 제출 폴더의 `manifest.txt`에 별도로 남긴다.

## 재현 환경과 명령

Windows, OpenJDK 호환 Java 17 API, 로컬 JDK 22.0.1, `javac --release 17 -encoding UTF-8`을 사용했다. 외부 게임 라이브러리는 없다. 루트에서 다음을 실행한다.

~~~powershell
.\build.bat
java -cp bin tetris.test.Week11Test
java -cp bin tetris.test.Week12Test 5.1
java -cp bin tetris.test.Week12Test 5.2
java -cp bin tetris.test.Week13Test
java -cp bin tetris.test.BoardSyncTest
java -cp bin tetris.test.AttackChatTest
java -cp bin tetris.test.MatchTest
java -cp bin tetris.test.BoardSyncGuiTest
java -cp bin tetris.test.AttackGuiTest
java -cp bin tetris.test.MatchGuiTest artifacts/final/screens
~~~

로그 저장 실행에는 JVM 옵션 `-Dfile.encoding=UTF-8`, `-Dstdout.encoding=UTF-8`, `-Dstderr.encoding=UTF-8`을 사용했다. Week11Test는 포트 5111을 쓰며 입장 전 오류, 중복 거절, JOIN_OK와 START 순서, 철수 대기 및 닉네임 재사용을 출력에서 확인했다. 다른 네트워크 검사는 임시 포트를 사용한다. 각 연결에는 수신자 하나만 두고 큐와 제한 시간으로 실제 응답 순서와 추가 수신 여부를 검사했다. GUI는 창 활성화와 포커스가 필요하다.

## 제출본에서 증빙 찾기

| 상대 경로 | 내용 |
| --- | --- |
| `artifacts/final/week13/` | 13주차 당시 공격·채팅, 화면, 판 동기화 검사 |
| `artifacts/final/tests/` | 최종 빌드, 11~13주차 검사, 동시 패배·중복 요청·연결 종료와 서버 로그 |
| `artifacts/final/gui/` | 실제 Swing 창을 대상으로 실행한 세 가지 검사와 서버 로그 |
| `artifacts/final/screens/` | 대기, 시작, 동기화, 공격·채팅, 승패, 동의, 재대결, 2·3판 결과, 종료 등 10장 |
| `artifacts/final/demo-local.mp4` | 두 창 콘텐츠를 나란히 기록한 13초 영상. 1450×688, 8fps, 104프레임 전체 디코딩 확인 |
| `artifacts/final/reproduction.log` | 임시 변형본의 오류 재현 실험. 의도된 실패 로그는 정상 실행 결과와 분리했다. |

공격 장면은 두 줄을 완성할 판을 미리 준비했고, 둘째와 셋째 판은 상단 초과 조건을 설정했다. 자동화가 Swing 액션과 타이머를 실행하고 실제 소켓으로 결과를 받았다. [시연 순서](demo_guide.md), [메시지 규약](protocol.md), [보고서 교정표](report_corrections.md)에 재현 방법과 검증 범위를 정리했다.

## 남은 확인

두 대의 PC를 이용한 LAN 시연과 촬영은 별도 환경이 필요하다. 원본 PDF의 실제 제출일은 학교 제출 이력으로 확인해야 한다. 10~15주차 원본 PDF는 수정하지 않았다. 편집 가능한 보고서 원본이 없어 Markdown 합본과 교체 문장을 준비했다.

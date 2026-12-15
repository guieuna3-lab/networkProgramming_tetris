# 14·15주차 승패 판정과 재대결 통합 보고서

## 1. 기본 정보

네트워크 프로그래밍 · 실시간 2인 대전 테트리스 팀 · 장현빈, 임수민

프로젝트는 Java Socket 기반 2인 실시간 대전 테트리스 게임이다. 14·15주차 과제표에 맞춰 두 주를 합쳐 기록했다. 2026년 12월 15일 Windows에서 실제 서버와 클라이언트를 사용해 세 판의 결과와 두 차례의 재대결을 확인했다.

## 2. 구현 범위

기존 Git 이력에서 장현빈은 서버 입장과 판 동기화, 임수민은 판과 화면, 이동·회전, 방해 줄과 채팅 화면을 구현했다. 이번 통합에서는 Codex를 사용해 GameRoom의 판정·퇴장·재대결, ClientHandler의 입력 검증, GameClient의 종료 처리, GameFrame의 승패·전적·조작 상태를 연결했다. 기존 팀원 작업과 통합 검증을 구분했다.

## 3. 경기 흐름

처음 두 명이 모이면 각자 JOIN_OK를 받은 뒤 START를 받는다. 경기 도중 한쪽에서 새 블록이 나오지 않거나 고정된 칸이 보드 위로 밀려나면 해당 창은 입력과 자동 낙하를 멈추고 자신의 ID로 GAMEOVER를 한 번 보낸다. 서버는 같은 방의 상대를 승자로 정한다. 결과가 도착하면 두 창 모두 승패 기록을 갱신하고 재대결 버튼을 켠다.

첫 동의자는 상대 응답을 기다린다. 두 번째 사람이 동의하면 서버가 같은 방에서 START를 다시 보낸다. 기존 Board 객체를 비우므로 BoardView가 가리키는 대상은 유지된다. 채팅 기록과 세션 승패는 유지하고 판, 점수, 진행 중인 블록, NEXT와 방해 줄은 새로 시작한다.

## 4. 핵심 코드

`src/tetris/server/GameRoom.java`의 synchronized gameOver 안에서 최초 한 번만 상태를 바꾼다.

~~~java
ClientHandler winner = opponent(loser);
if (state != State.PLAYING || winner == null) return;
state = State.FINISHED;
String result = "/RESULT " + winner.getPlayerId();
~~~

같은 문자열을 두 연결의 송신 큐에 각각 한 번 넣는다. 동기화는 실행 순서를 정하지만, 두 번째 호출 자체를 없애지는 않는다. FINISHED에서 재신고를 거부해야 한다. 화면 역시 PLAYING이나 AWAITING_RESULT에서만 RESULT를 받아 중복 집계를 막는다.

~~~java
if (state != State.FINISHED || other == null || !rematchWanted.add(sender)) return;
if (rematchWanted.contains(other)) startGame();
else other.send("/REMATCH " + sender.getPlayerName());
~~~

동의를 연결별 집합에 남기므로 한 사람이 반복해도 인원은 늘지 않는다. startGame은 PLAYING으로 바꾸고 집합을 비운다. 퇴장 시 WAITING으로 돌아가며 남은 사람에게 OPP_LEFT만 전달한다. 소켓 쓰기는 방 잠금 밖에서 처리한다. 동시에 읽기와 쓰기가 실패해도 GameClient.shutdown의 원자적 상태 변경에 성공한 쪽만 종료를 통지한다.

## 5. 문제 해결과 검증

### 오류 재현 실험

아래 비교는 이번 통합 시점에 임시 소스에서 수행한 실험이다. 의도적으로 바꾼 부분은 배포 코드에 포함하지 않았다. 원자료는 제출본의 `artifacts/final/reproduction.log`와 정상 실행 로그에 있다.

| 조건 | 재현한 현상 | 최종 코드에서 확인한 결과 |
| --- | --- | --- |
| 진행 상태 검사 없이 두 사람이 동시에 신고 | 서로 다른 승자 ID가 연달아 도착 | 한 판에 같은 결과를 각자 한 번 받음 |
| 상대 퇴장 통지 생략 | 상대 소켓 종료 후 남은 쪽에서 700ms 동안 수신 없음 | OPP_LEFT 뒤 타이머와 키 조작이 멈춤 |
| 재대결 때 FINISHED를 유지 | 두 번째 판에서 채팅은 도착하지만 결과가 오지 않음 | 새 판마다 PLAYING으로 바꿔 세 판 모두 판정 |

### 통합 테스트 11개

Windows와 JDK 22.0.1, Java 17 호환 빌드, localhost의 실제 TCP 연결에서 확인했다. GUI는 Swing 이벤트 스레드에서 동작을 호출했다. 두 줄 제거와 상단 초과는 테스트 판을 설정했다.

| 번호 | 검증 | 관측 결과 | 근거 |
| ---: | --- | --- | --- |
| 1 | 입장 전 명령과 닉네임 중복 | 통과. ERROR 입장전과 JOIN_FAIL 닉네임중복 수신 | Week11Test 로그, BoardSyncTest |
| 2 | 두 명 입장 후 세 번째 접속 | 통과. JOIN_OK 다음에 START. 세 번째는 2번 방 대기 | Week11Test, AttackChatTest |
| 3 | 이동·회전·충돌·줄 제거 | 통과. 오른쪽 벽 회전 거절, 인접 두 줄 제거, 두 줄 300점 | Week12Test 5.1·5.2, Week13Test |
| 4 | 판 동기화와 ID 위조 | 통과. 양방향으로 고정 칸과 점수 반영, 위조 ID 미전달 | BoardSyncTest, BoardSyncGuiTest |
| 5 | 두 줄 제거와 공격 수신 | 통과. 현빈 300점, 수민은 고정 전 대기 1줄, 고정 후 회색 9칸 | AttackGuiTest, MatchGuiTest |
| 6 | 한글·특수문자와 입력 포커스 | 통과. 본문이 각 창에 한 번 표시되고 타이핑 중 자동 낙하 유지, 전송 직후 이동 | AttackChatTest, MatchGuiTest |
| 7 | 일반 및 동시 패배 | 통과. 소켓 두 개에서 한 판에 같은 RESULT를 각 1회 수신 | MatchTest |
| 8 | 경기 중 상대 창 닫기 | 통과. 상대 퇴장 표시, 타이머·키·재대결 중지, 새 상대 입장 가능 | BoardSyncTest, MatchGuiTest |
| 9 | 서버 먼저 종료 | 통과. 두 창에 종료 표시, 채팅과 조작 중지, 통신 스레드 종료 | MatchGuiTest, MatchTest |
| 10 | 한 명과 두 명의 재대결 동의 | 통과. 한 명은 알림만 전달, 중복 무시, 양쪽 동의 후 0점으로 시작 | MatchTest, MatchGuiTest |
| 11 | 재대결 후 패배 | 통과. 첫 판 현빈 1승 0패, 둘째 판 후 1승 1패, 셋째 판 후 양쪽 합계 3승 3패 | MatchGuiTest |

첫 판은 수민의 블록 생성 실패, 둘째 판은 현빈의 상단 초과, 셋째 판은 두 창의 동시 패배 조건으로 끝냈다. 서로 다른 테스트 실행의 승자 ID는 달라질 수 있다. 판정의 기준은 같은 판에서 양쪽이 받은 ID와 횟수다.

제출본 `artifacts/final/screens/`에서 05는 첫 결과, 06은 한 명의 동의, 07은 재대결 직후, 08·09는 다음 두 판의 결과, 10은 서버 종료를 보여준다. 명령과 전체 증빙 위치는 [완료 기록](final_completion.md)에 정리했다.

## 6. 남은 확인

같은 PC의 두 창을 사용했다. 실제 두 PC 사이의 LAN 연결과 두 PC를 함께 촬영하는 시연은 미실행이다. [시연 안내](demo_guide.md)에 접속법과 촬영 순서를 정리했다. 세션 기록은 프로그램을 닫으면 사라진다.

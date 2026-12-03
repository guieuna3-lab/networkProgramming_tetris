# 12주차 서버·네트워크 작업 기록

작업일: 2026-12-03. 담당 범위: 장현빈의 판 직렬화, BOARD 송신, 서버 ID 검증·중계 및 필요한 GUI 연결.

## 초기 구현 시점의 기준과 보존 사항

- `git fetch origin` 완료. main과 origin/main은 `38b8a9860a7bd55971a84ed36efbaf4bc3982cb4`.
- 기준 브랜치: `origin/feature/game-logic`.
- BASE_SHA: `2a4ded7a6714f332084dbd900e8bb2d30fef4574`.
- main은 위 팀원 커밋의 조상이며, 게임 로직은 아직 main에 포함되지 않았다. PR 번호나 상태는 별도 API로 재조회하지 않았다.
- 새 작업 브랜치: `feature/week12-board-sync`. 시작 당시 미커밋 변경 없음. main·팀원 브랜치 수정, commit, push, PR 생성, 원격 병합은 하지 않았다.
- 선행 팀원 코드: Board 회전·충돌·고정·줄 제거·점수·hardDrop, Piece 회전, GameFrame 키 입력·타이머, Week12Test 5.1·5.2를 그대로 기반으로 사용했다. AGENTS.md는 저장소에서 발견되지 않았다.

후속 통합: 사용자 승인 후 임수민 PR #6을 코드 검토·원본 빌드·5.1/5.2 테스트·CI 확인 뒤 머지했다. 머지 커밋은 `f6923f4b5733b4ce900fe44094b725161a4ac37c`이며, 작업 브랜치에 fast-forward로 반영하여 기존 미커밋 구현을 보존했다. 통합 후 전체 빌드, BoardSyncTest, Week12Test 5.1/5.2, 실제 두 창의 BoardSyncGuiTest가 모두 통과했다. 재검증 로그는 `logs/merge-*.log`에 있다.

## 파일별 변경

| 파일 | 변경 |
| --- | --- |
| `common/BoardCodec.java` | 20×10 판 인코딩·독립 배열 디코딩, 숫자와 BOARD 세 필드 검증 |
| `game/Board.java` | encode/decode 위임, START 시 기존 객체를 초기화하는 reset 추가 |
| `server/ClientHandler.java` | BOARD 파싱, 실제 ID 비교, 위조·잘못된 메시지 무시 후 연결 유지 |
| `server/GameRoom.java` | 시작 상태·구성원·두 명 조건 확인, 상대 한 명에게만 synchronized 중계 |
| `server/ServerMain.java` | GameServer로 실행 위임 |
| `client/GameClient.java` | 지속 소켓, UTF-8, 단일 수신 스레드, 순서를 유지하는 비동기 송신, close |
| `client/ClientMain.java` | host/port/선택 닉네임으로 실제 GameFrame 연결 |
| `ui/GameFrame.java` | JOIN_OK/START/BOARD 처리, EDT 갱신, afterLock 공통 송신, 창 종료 정리 |
| `ui/BoardView.java` | 예약 셀 값 8을 회색으로 표시 |
| `test/BoardSyncTest.java` | codec 및 다중 방 네트워크 assertion 테스트 |
| `test/BoardSyncGuiTest.java` | 실제 Swing 창 두 개의 대기·시작·고정·점수·종료 자동 검증 |
| `README.md`, `run-client.bat` | 실제 실행법·닉네임 인자·현 구현 상태 안내 |

## 핵심 동작

`Board.encode()`는 고정 cells만 행 우선으로 200자 직렬화한다. null·행/열 크기·셀 값·문자 범위를 검사하며 decode 호출마다 새 배열을 반환한다. 점수는 0 이상 int이고 ASCII 숫자만 허용한다. 서버가 연결에 배정한 ID와 메시지 ID가 다르면 `ID 불일치 무시`를 기록한다.

방은 시작 상태, 두 명, 송신자 구성원 여부를 확인한다. sender에게 echo하지 않으며 다른 방을 순회하지 않는다. 입장 전 BOARD는 기존 `/ERROR 입장전`, 혼자 대기 중인 방에서는 중계하지 않는다. 잘못된 메시지는 해당 메시지만 버리고 다음 줄을 계속 처리한다.

연결과 수신은 EDT 밖에서 실행한다. 송신도 전용 executor가 담당하므로 GUI에서 소켓 쓰기로 멈추지 않는다. 메시지 콜백은 `SwingUtilities.invokeLater`로 EDT에서 처리한다. 상대 cells는 기존 opponentBoard 배열에 복사하므로 BoardView 참조가 유지된다. 상대에게 Piece를 spawn하지 않는다.

Timer는 `lockPiece()` 한 번, Space는 내부에서 lock하는 `hardDrop()` 한 번을 호출한다. 기존 lockPiece가 줄 제거와 점수를 이미 확정하므로 afterLock은 이를 반복하지 않고 BOARD 한 번을 큐에 넣은 뒤 다음 블록을 생성한다. 이동·회전은 전송하지 않는다. START 전에는 타이머·키 조작·BOARD 송신을 시작하지 않는다.

## 실행한 검증과 로그

`.\build.bat` 전체 빌드 성공. 로그 수집 시 동등한 `javac --release 17 -encoding UTF-8 -d bin @bin/sources.txt`도 실행했다. 실행 JDK는 22이며 release 17로 컴파일했다. JDK 17 런타임 자체에서 실행한 것은 아니다.

| 실행 | 결과 | 로그 |
| --- | --- | --- |
| 전체 javac 빌드 | 종료코드 0 | `logs/build.log` |
| `java -cp bin tetris.test.BoardSyncTest` | 모든 명시적 assertion 통과 | `logs/week12-board-sync.log` |
| 위 테스트가 띄운 ServerMain | 위조 ID 및 형식 오류 무시 로그 확인 | `logs/week12-server.log` |
| `java -cp bin tetris.test.Week12Test 5.1` | 인접 2줄 제거 assertion 통과 | `logs/week12-5.1.log` |
| `java -cp bin tetris.test.Week12Test 5.2` | 불가능한 회전 거절·오른쪽 벽 고정 assertion 통과 | `logs/week12-5.2.log` |
| `java -cp bin tetris.test.Week11Test` | 시나리오 실행·출력 확인, 종료코드 0만으로 통과 주장하지 않음 | `logs/week11-scenario.log` |
| `java -cp bin tetris.test.BoardSyncGuiTest 59107` | 실제 창 두 개·소켓의 GUI assertion 통과 | `logs/week12-gui.log`, `logs/week12-gui-server.log` |

네트워크 assertion은 200자 왕복·독립 배열·낙하 블록 제외, null/199/201자/잘못된 문자/배열/셀/점수/누락 필드, 정확히 한 번 중계, echo·다른 방 전달 없음, 위조 ID 미전달, 오류 이후 정상 메시지 복구, 실제 JOIN_OK ID 사용, 입장 전 오류·중복 이름·JOIN_OK 다음 START·이름 해제, 역방향 전달과 int 최대 점수를 확인한다. 각 소켓 입력은 GameClient의 수신 스레드 하나만 읽는다.

GUI 자동 검증은 첫 사용자 대기와 키 차단, 두 번째 입장 후 양쪽 시작, 한 줄 제거 시 Space와 Timer 경로 각각 점수 100 및 상대 고정 판 일치, 상대 Piece 없음, 값 8 렌더링, 창 종료 후 통신 스레드 종료를 확인한다. 테스트가 판을 준비하고 Space 액션을 프로그램으로 호출하며 Timer는 실제 Swing 타이머를 작동시킨다.

로그는 로컬 파일이며 기존 `.gitignore`의 `*.log` 규칙으로 추적되지 않는다. 콘솔 로그 수집에는 UTF-8 JVM 출력 설정을 사용했다. PowerShell에서 `-D...` 인자는 작은따옴표로 감싸야 한다. 초기 로그 수집 때 따옴표 없는 JVM 인자가 잘못 해석되었고, 이를 수정하여 재실행했다.

미실행: 사람이 직접 키보드로 플레이하면서 화면을 육안 확인하는 수동 검증, 실제 다른 PC 간 LAN 연결, JOIN_FAIL 팝업의 수동 확인, 장시간·성능 시험. 화면 캡처나 성능 수치를 생성한 것으로 주장하지 않는다.

## Windows VS Code 실행과 캡처

프로젝트 루트에서 한 번 `.\build.bat`을 실행한다. 아래 명령은 각각 다른 터미널에서 실행한다.

```powershell
java -cp bin tetris.server.ServerMain 5000
java -cp bin tetris.client.ClientMain localhost 5000 현빈
java -cp bin tetris.client.ClientMain localhost 5000 수민
```

배치로는 `.\run-server.bat 5000`, `.\run-client.bat localhost 5000 현빈`, `.\run-client.bat localhost 5000 수민`이다. VS Code F5의 Server도 동일한 실제 서버를 실행하고 Client는 닉네임 입력창을 표시한다.

직접 촬영할 자료:

1. 첫 사용자만 연결했을 때 대기 화면, 두 번째 입장 후 양쪽 시작 화면.
2. 창 두 개를 나란히 두고 Space 고정 후 내 고정 판과 상대 창의 상대 판이 같은 장면. 낙하 블록은 공유되지 않는 것이 정상이다.
3. 자연 낙하로 고정되는 장면과 줄 제거 후 누적 점수가 상대 창에 반영된 장면. 채팅 입력창 밖에 포커스를 둔다.
4. `BoardSyncTest` 실행의 `PASS forged ID not delivered`와 서버 로그의 `ID 불일치 무시`를 함께 캡처한다. 수신 부재는 타임아웃 assertion으로 검증한 결과임을 설명한다.
5. 같은 테스트의 `PASS codec: 200 digits, round trip...` 결과를 캡처한다.

보고서에는 위 구현 사실과 실제 assertion 결과를 사용할 수 있다. GUI 자동 검증은 수동 플레이로 표현하지 않는다. 보고서 PDF는 수정하지 않았다.

## 임수민에게 전달할 공동 파일 변경

Board에 encode/decode/reset을 추가했으며 회전·충돌·점수 계산은 유지했다. GameFrame의 Timer/Space에서 기존 spawnNextPiece 호출을 afterLock으로 연결했다. hardDrop 안에 lockPiece가 있으므로 추가 lockPiece나 clearLines를 넣으면 안 된다. afterLock에서 네트워크 송신 뒤 spawnNextPiece를 호출한다. START는 기존 Board 객체를 reset하고, 상대 판에는 Piece를 생성하지 않는다. BoardView의 색상 배열에 값 8 회색만 추가했다. Week12Test와 기존 테스트는 보존했다.

13주차 이후 미구현: 공격·방해 줄 생성, 실제 채팅 송수신, GAMEOVER/RESULT/OPP_LEFT/REMATCH, 승패 기록. 상대 퇴장 알림과 승패 동기화도 아직 없으며 로컬 블록 생성 실패는 해당 창의 진행만 멈춘다.

# ORBIT DROP · 네트워크 블록 대전

## 바로 실행

압축을 풀고 JDK 17 이상이 설치된 Windows에서 **`play.bat`을 더블클릭**하세요. PowerShell에서는 프로젝트 폴더에서 `.\play.bat`을 실행합니다.

- **혼자 할 때**는 닉네임을 확인하고 CPU 대전의 **보통** 또는 **빠르게**를 누르세요. 전용 서버와 CPU가 자동으로 시작됩니다.
- **둘이 할 때**는 한 명이 **방 만들기**를 누릅니다. 다른 한 명은 방장의 IP와 같은 포트를 입력하고 **참가하기**를 누르세요. 같은 PC에서는 시작 화면 두 개와 서로 다른 닉네임을 사용합니다. 기본 주소는 `127.0.0.1`, 포트는 `5000`입니다.
- 게임 창을 닫으면 메뉴로 돌아갑니다. 방장이 게임 창을 닫으면 그 방장이 연 서버도 함께 종료됩니다. 시작 화면까지 닫으면 프로그램이 종료됩니다.

| 키 | 동작 |
| --- | --- |
| ← → / ↑ / ↓ | 좌우 이동 / 시계 방향 회전 / 한 칸 내리기 |
| Space | 고스트가 가리키는 위치에 즉시 고정 |
| C | 블록 보관 또는 교환. 다음 고정까지 한 번만 사용 |
| G | 고스트 켜기와 끄기 |
| Enter | 채팅 입력창으로 이동. 다시 누르면 전송하고 게임 조작으로 복귀 |

왼쪽 YOU는 내 판, 오른쪽 RIVAL은 상대가 고정한 판입니다. 중앙에 HOLD, NEXT, 콤보와 받은 방해 줄 수가 표시됩니다. 상단의 BGM과 효과음 버튼은 각각 소리를 켜고 끕니다. 두 창을 함께 실행할 때는 한쪽의 소리를 끄면 또렷하게 들립니다.

[시연과 녹화 방법](docs/demo_guide.md) · [게임 규칙과 검증 범위](docs/arcade.md)

## Eclipse에서 실행하기

1. Eclipse IDE for Java Developers에서 JDK 17 이상을 선택합니다. ZIP을 풀고 **File → Import → General → Existing Projects into Workspace**에서 `.project`가 든 `OrbitDrop` 폴더를 선택합니다. 소스는 `src`, 출력은 `bin`, 인코딩은 UTF-8입니다.
2. **Project → Build Project**로 빌드합니다. 자동 빌드가 켜져 있으면 저장 시 빌드됩니다. JavaSE-17을 찾지 못하면 Preferences → Java → Installed JREs → Execution Environments에서 호환 JDK를 지정합니다.
3. **Run → Run Configurations → Java Application**에서 공유 설정 **OrbitDrop 01 Server → OrbitDrop 02 Nova → OrbitDrop 03 Rio** 순서로 각각 실행합니다. 앞서 띄운 프로세스는 그대로 둡니다. 같은 PC의 TCP 5000을 사용합니다. 대전 메뉴만 열 때는 **OrbitDrop Arcade**를 사용합니다.
4. 게임 창 두 개를 닫고 서버 콘솔의 Terminate를 누릅니다. 테스트 클래스는 정상 대전 실행에 필요하지 않습니다.

## 1. 프로젝트 개요

네트워크를 통해 두 명의 사용자가 테트리스 대전을 진행하는 프로그램입니다.
두 명씩 같은 방에 들어가면 대전이 시작됩니다. NEXT에 다음 블록이 표시되고, 두 줄 이상 지우면 상대에게 방해 줄을 보냅니다. 채팅은 같은 방에만 전달됩니다. 경기 종료 후에는 누적 승패가 표시되고, 양쪽이 재대결을 누르면 같은 방에서 다시 시작합니다.

## 2. 사용 기술

| 구분 | 내용 |
| --- | --- |
| 언어 | Java (JDK 17 이상, 개발 기준 JDK 22) |
| GUI | Java Swing |
| 네트워크 | Java Socket (TCP) |
| 빌드 | 별도 빌드 도구 없이 `javac` / VS Code Java 확장 |
| 개발 환경 | Windows, VS Code |

외부 라이브러리를 사용하지 않으므로 Maven/Gradle 없이 JDK만으로 빌드합니다.

## 3. 프로젝트 폴더 구조

```
.
├── src/tetris/
│   ├── client/   클라이언트 실행 및 서버 연결        (ClientMain)
│   ├── server/   서버 실행 및 클라이언트 관리        (ServerMain)
│   ├── game/     테트리스 게임 로직 (UI·소켓과 무관한 순수 로직)
│   ├── ui/       Swing 기반 GUI                      (GameFrame)
│   └── common/   서버·클라이언트 공용 코드, 프로토콜 (Protocol)
├── .vscode/      팀 공용 VS Code 설정 (소스 경로, 실행 구성, 추천 확장)
├── .github/      PR 템플릿, Java 17 빌드와 회귀 테스트를 실행하는 GitHub Actions
├── .gitattributes    줄바꿈 통일 규칙 (.bat은 CRLF, 나머지는 LF)
├── play.bat          빌드 후 대전 메뉴 실행 (ArcadeMain)
├── build.bat         src 아래 모든 .java 컴파일 (결과물: bin/)
├── run-server.bat    빌드 후 서버 실행
├── run-client.bat    빌드 후 클라이언트 실행
├── GITHUB_GUIDE.md   Git/GitHub 협업 가이드
└── README.md
```

`bin/` 폴더는 컴파일 결과물이므로 Git에 올라가지 않습니다.

## 4. 개발 환경 설정 방법

1. **JDK 설치** (17 이상). 설치 후 터미널에서 확인합니다.
   ```
   java -version
   javac -version
   ```
2. **소스 준비**
   이 버전은 제출 ZIP을 압축 해제하여 사용합니다. 원격 저장소는 아래 명령으로 받을 수 있습니다.
   ```
   git clone https://github.com/guieuna3-lab/networkProgramming_tetris.git
   ```
3. **VS Code로 폴더 열기** 후, 추천 확장 설치 알림이 뜨면 **Extension Pack for Java**를 설치합니다.
   (알림이 없으면 확장 탭에서 `Extension Pack for Java`를 검색해 설치)

소스 경로(`src`)와 출력 경로(`bin`)는 `.vscode/settings.json`에 이미 설정되어 있습니다.

Git과 GitHub 사용법, 팀 협업 규칙은 [GITHUB_GUIDE.md](GITHUB_GUIDE.md)를 참고하세요.

## 5. 서버 및 클라이언트 실행 방법

시작 화면을 쓸 때는 VS Code에서 **Orbit Drop**을 선택하고 F5를 누르거나 `play.bat`을 사용하세요. 서버를 독립 실행하려면 아래 방법으로 서버를 먼저 실행하고 클라이언트를 실행합니다. 기본 포트는 `5000`입니다.

### 방법 A. VS Code

`실행 및 디버그`(Ctrl+Shift+D)에서 **Server** 또는 **Client**를 선택하고 F5를 누릅니다.

### 방법 B. 배치 파일

```
.\run-server.bat              서버 실행 (포트 5000)
.\run-server.bat 6000         포트를 지정하여 실행

.\run-client.bat              localhost:5000 에 접속
.\run-client.bat 192.168.0.10 5000 현빈    다른 PC의 서버에 접속
```

VS Code 기본 터미널(PowerShell)에서는 앞의 `.\`를 반드시 붙여야 합니다. 탐색기에서 더블클릭해도 실행됩니다.

2인 대전 테스트 시에는 터미널을 3개 열어 서버 1개와 클라이언트 2개를 실행합니다.

### 방법 C. 직접 명령어

```
.\build.bat
java -cp bin tetris.server.ServerMain 5000
java -cp bin tetris.client.ClientMain localhost 5000 현빈
java -cp bin tetris.client.ClientMain localhost 5000 수민
```

`build.bat`은 `src` 아래의 모든 `.java` 파일을 `--release 17` 옵션으로 컴파일합니다.
JDK 17보다 높은 버전을 쓰더라도 JDK 17에 없는 문법·API를 쓰면 컴파일 오류가 나므로, 팀원 간 JDK 버전이 달라도 안전합니다.

위의 서버와 각 클라이언트는 서로 다른 터미널에서 실행합니다. `ClientMain [host] [port] [nickname]`에서 닉네임을 생략하면 입력창이 나옵니다. 첫 사용자는 대기하며 두 번째 입장 후 게임이 시작됩니다. 중복 닉네임 등 입장 실패 시 사유를 표시하고 창을 닫습니다. 다른 닉네임으로 다시 실행하세요.

좌우 이동: ←/→, 회전: ↑, 한 칸 내리기: ↓, 즉시 고정: Space. 채팅 입력창에 포커스가 있으면 게임 키를 받지 않습니다. 이모티콘으로 내용을 입력하고 Enter 또는 전송 버튼을 누르면 게임판으로 포커스가 돌아옵니다. ‘반가워요!’와 ‘한 판 더!’ 버튼은 입력 중인 내용을 유지하고 해당 문장을 즉시 전송합니다. 상대가 없을 때 입력한 문장은 상대 입장 후 직접 전송합니다.

`ServerMain`은 실제 `GameServer`에 위임하므로 VS Code, 배치 파일, 직접 명령이 같은 서버를 실행합니다.

## 6. 판 동기화와 검증

메시지는 UTF-8 한 줄 `/BOARD <ID> <점수> <200자리게임판>`입니다. 위에서 아래, 왼쪽에서 오른쪽 순서이며 0~8만 허용합니다. 낙하 중 블록은 제외합니다. 고정·줄 제거·점수 계산 후 한 번 전송하고 다음 블록을 생성합니다. 서버는 연결에 배정한 ID와 일치하는 메시지만 같은 방 상대에게 중계합니다.

```powershell
.\build.bat
java -cp bin tetris.test.BoardSyncTest
java -cp bin tetris.test.Week12Test 5.1
java -cp bin tetris.test.Week12Test 5.2
```

`BoardSyncTest`는 별도 서버 프로세스를 자동으로 띄우고 종료하며, 응답 큐·타임아웃·assertion으로 검증합니다. 서버 로그는 `logs/week12-server.log`입니다. 기존 `Week11Test`는 출력 시나리오이므로 종료코드만으로 전체 통과를 판정하지 않습니다.

GUI 자동 검증은 별도 터미널에서 `java -cp bin tetris.server.ServerMain 5000`을 실행한 뒤 `java -cp bin tetris.test.BoardSyncGuiTest 5000`으로 실행합니다. 실제 창 두 개와 소켓을 사용하며 테스트용 판을 준비하여 Space 액션과 Swing Timer 고정을 검사합니다. 직접 키를 누르는 수동 검증과는 구분합니다.

12주차 당시의 구현과 테스트 내역은 [12주차 작업 기록](docs/week12_server_notes.md)에 보존했습니다.

## 7. 공격과 채팅, 경기 종료와 재대결

한 번에 1·2·3·4줄을 없애면 각각 100·300·500·800점을 얻고 상대에게 0·1·2·4줄을 보냅니다. 받은 줄은 내 블록이 고정된 뒤 적용됩니다. 회색 줄마다 한 칸이 비어 있습니다. 보드 상단을 넘으면 진행을 멈춥니다.

상단 초과 또는 다음 블록 생성 실패 시 타이머와 키 입력이 멈추고 서버의 판정을 기다립니다. 한 판에 처음 도착한 유효한 패배 신고로 승자가 정해집니다. 종료 후에도 채팅이 가능합니다. 한 사람만 재대결을 요청하면 상대방에게 알리고 두 사람이 모두 동의하면 판, 점수, 다음 블록과 대기 공격을 초기화합니다. 승패는 창을 닫기 전까지 유지됩니다.

상대가 나가면 별도 승패 없이 새 상대를 기다립니다. 서버 연결이 끊겼다면 클라이언트를 다시 실행하세요. 자동 재접속과 전적 파일 저장은 지원하지 않습니다.

### 추가 검증

아래 테스트는 서버가 필요하면 임시 포트에서 직접 실행하고 종료합니다. 마지막 세 개는 창을 표시할 수 있는 환경에서 진행하세요. 로컬 화면만 보려면 `java -cp bin tetris.test.GameFrameTest`를 사용하세요.

~~~powershell
java -cp bin tetris.test.Week13Test
java -cp bin tetris.test.AttackChatTest
java -cp bin tetris.test.MatchTest
java -cp bin tetris.test.BoardSyncGuiTest
java -cp bin tetris.test.AttackGuiTest
java -cp bin tetris.test.MatchGuiTest
~~~

## 8. 과제 자료

- [주차별 완료 상태와 재현 명령](docs/final_completion.md)
- [최종 메시지 규약](docs/protocol.md)
- [13주차 보고서](docs/week13_report.md)와 [14·15주차 합본 및 통합 테스트](docs/week14_15_report.md)
- [기존 보고서 교정표](docs/report_corrections.md)
- [두 PC 접속과 시연 순서](docs/demo_guide.md)

개인 제출 ZIP에는 공통 보고서, 공통 영상, 본인 발표 영상과 소스 ZIP이 들어갑니다. 위 문서의 주차별 경로와 짧은 녹화 예시는 개발 기록입니다. 소스 ZIP에 과거 산출물과 빌드 결과는 포함하지 않습니다.

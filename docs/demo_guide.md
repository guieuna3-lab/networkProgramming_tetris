# 두 사람이 대전하는 방법과 시연 순서

## 같은 PC에서 준비

JDK 17 이상이 설치된 Windows에서 압축을 풀고 프로젝트 루트에서 `.\build.bat`을 실행한다. 아래 세 줄은 위에서부터 각각 별도 PowerShell 창에서 실행한다. 첫 번째 플레이어의 대기 장면을 확인한 후 두 번째 플레이어를 실행한다.

~~~powershell
java -cp bin tetris.server.ServerMain 5000
java -cp bin tetris.client.ClientMain localhost 5000 현빈
java -cp bin tetris.client.ClientMain localhost 5000 수민
~~~

## 두 PC에서 접속

두 PC에서 같은 버전을 빌드한다. 같은 LAN에 연결하고 첫 번째 PC에서만 서버를 실행한다. 서버 PC에서 `ipconfig`로 사용 중인 네트워크 어댑터의 IPv4 주소를 찾는다. 예를 들어 주소가 192.168.0.10이라면 두 번째 PC에서 다음 명령으로 접속한다.

~~~powershell
java -cp bin tetris.client.ClientMain 192.168.0.10 5000 수민
~~~

서버 PC의 클라이언트는 localhost를 사용한다. 접속하지 못하면 서버가 먼저 실행됐는지, IP와 포트가 일치하는지, 해당 사설 네트워크에서 Java의 TCP 5000 연결이 허용되는지 확인한다. 닉네임은 서로 다르고 공백이 없어야 한다.

## 시연과 촬영 확인표

1. 두 화면을 함께 촬영한다. 첫 사용자는 대기 중이며 두 번째 사용자가 입장하면 상대 이름이 보이고 자동 낙하가 시작된다.
2. 좌우로 이동하고 ↑로 회전한다. ↓는 한 칸 이동, Space는 즉시 고정이다. 고정 전 NEXT 모양이 다음 블록과 같은지, 고정한 칸만 상대 작은 판에 보이는지 보여준다.
3. 현빈은 아래 두 줄에 같은 두 칸씩 비워 두고 O 블록을 넣는다. 점수가 300점 늘어난다. 수민이 현재 블록을 고정하면 구멍 하나가 있는 회색 줄이 아래에 생긴다.
4. 수민이 채팅에 `한 판 더!  a|b / c`를 입력하고 ^^를 누른 뒤 Enter로 전송한다. 양쪽에 한 번씩 표시되고 바로 방향키로 움직일 수 있는지 확인한다.
5. 수민이 중앙에 계속 쌓아 새 블록이 나오지 않게 한다. 현빈의 승리와 수민의 패배, 두 창의 전적을 보여준다. 결과 화면에서 GG를 전송한다.
6. 한 명만 재대결을 누르면 대기와 요청 안내가 각각 보인다. 다른 한 명도 누르면 빈 판과 점수 0, 유지된 전적을 보여준다. 두 번째 판도 종료해 결과가 다시 표시되는지 확인한다.
7. 재시작 후 한 창을 닫아 상대 퇴장과 조작 정지를 보여준다. 서버는 서버 창에서 Ctrl+C로 종료한다.

## 로컬 자동 시연 자료

제출본의 `artifacts/final/demo-local.mp4`는 localhost 서버에 접속한 두 Swing 창의 콘텐츠를 초당 8프레임으로 기록한 13초 영상이다. 1번 창은 현빈, 2번 창은 수민이다. 두 줄 제거 및 상단 초과 장면에는 테스트용 판을 설정했다. 실제 두 PC에서 촬영할 때는 위 확인표를 따른다.

`java -cp bin tetris.test.MatchGuiTest artifacts/final/screens`는 실행 화면 PNG와 `bin/recording-*` 아래에 영상용 연속 PNG를 남긴다. 폴더 인자를 생략하면 녹화 없이 검사한다. 인코더가 있으면 출력된 폴더 경로로 바꿔 실행한다.

~~~powershell
ffmpeg -framerate 8 -i "bin/recording-번호/%05d.png" -vf "pad=ceil(iw/2)*2:ceil(ih/2)*2" -c:v libx264 -pix_fmt yuv420p -crf 16 -movflags +faststart demo-local.mp4
~~~

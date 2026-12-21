# LiveActivity — 왜 이 폴더가 `iosApp/iosApp/` 밖에 있나

**옮기지 마라. 안으로 옮기면 조용히 깨진다.**

이 프로젝트는 Xcode 16의 **동기화 그룹**(`PBXFileSystemSynchronizedRootGroup`)을 쓴다. 덕분에
파일을 추가·삭제할 때 `project.pbxproj`를 손대지 않아도 되는데, **그 그룹이 타깃에 묶여 있다**:

```
 PBXFileSystemSynchronizedRootGroup "iosApp"  path = iosApp
   membershipExceptions = ( Info.plist )      target = iosApp(앱)
```

즉 `iosApp/iosApp/` 아래 **모든 파일이 앱 타깃으로 자동 편입**되고 예외는 `Info.plist` 하나뿐이다.
위젯 코드를 거기 두면 **extension이 아니라 앱이 컴파일한다** — `@main` 두 개가 생기고, 앱이
`WidgetKit` 진입점을 들고 있게 된다.

그래서 **형제 폴더**로 둔다:

| 폴더 | 속한 타깃 | 내용 |
|---|---|---|
| `iosApp/LiveActivity/` | extension만 | 위젯 번들·뷰·`Info.plist`·로고 |
| `iosApp/LiveActivityShared/` | **앱 + extension 둘 다** | `RunvealActivityAttributes` |

`LiveActivityShared`가 양쪽에 들어가는 이유는 ActivityKit이 앱과 위젯을 **`ActivityAttributes` 타입
이름으로 짝짓기** 때문이다. 각자 같은 이름으로 따로 선언하면 모듈이 달라 짝이 안 맞는다.

## 타깃 경계를 넘지 못하는 것들

extension은 **별도 프로세스이자 별도 타깃**이라 앱 것을 그대로 쓸 수 없다:

- **디자인시스템** (`RunvealTheme`·`RunvealTypography`) — 앱 타깃 생성물이다. 위젯은 색·글자를
  자기 쪽에 둔다. 1차는 시스템 글꼴 + 16진수 색이고, **Figma 토큰으로 맞추는 건 다음 단계**다
- **Pretendard** — 앱 `Info.plist`의 `UIAppFonts`로 등록된다. 위젯에서 쓰려면 폰트 파일을 이
  폴더에 넣고 extension `Info.plist`에도 등록해야 한다(1차는 안 한다)
- **생성 이미지** (`RunvealImages`) — 앱 타깃이다. 그래서 `runveal_logo.png`를
  `design/images/`에서 **손으로 복사해 뒀다**. 로고가 바뀌면 여기도 갱신해야 한다
  (생성기가 이 폴더까지 복사하게 넓히는 건 다음 과제다)
- **sharedLogic(Kotlin)** — 링크하지 않는다. 정적 프레임워크라 사본이 `.appex`에 또 들어가고,
  별도 프로세스라 `RunvealRecorder` 같은 상태를 어차피 공유 못 한다. 화면에 필요한 값은 전부
  `ContentState`로 받는다

## 1차에서 뺀 것 (시안의 "개발 확인 후 적용")

- **회전 안내** — 잠금화면 우측 상단. `ContentState.accessory`에 case만 추가하면 되게 해 뒀다
- **하단 버튼 변형**(잠금화면 172 높이) — App Intent가 필요하고 러닝 트래커까지 건드린다

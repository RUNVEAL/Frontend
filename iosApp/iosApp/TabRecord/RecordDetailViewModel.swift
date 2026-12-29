import Foundation
import SharedLogic

/// Android `RecordDetailViewModel`에 해당한다 — DB 조회·포맷은 Kotlin `IosRecordDetail`이 하고,
/// 여기서는 화면 상태(시트·다이얼로그 노출)와 의도 처리만 맡는다.
@MainActor
final class RecordDetailViewModel: MviViewModel<RecordDetailIntent, RecordDetailState, RecordDetailEffect> {

    /// 지금 보고 있는 기록 — 이름 수정·삭제에 다시 쓴다(상태는 화면에 찍을 값만 들고 있다).
    private var trackId: String?

    init() {
        super.init(initialState: .loading)
    }

    override func handleIntent(_ intent: RecordDetailIntent) async {
        switch intent {
        case .load(let trackId):
            await load(trackId)

        case .renameClicked:
            updateReady { $0.isRenameSheetVisible = true }
        case .renameDismissed:
            updateReady { $0.isRenameSheetVisible = false }
        case .renameConfirmed(let name):
            await rename(name)

        case .exportGpxClicked:
            await exportGpx()

        case .deleteClicked:
            updateReady { $0.isDeleteDialogVisible = true }
        case .deleteDismissed:
            updateReady { $0.isDeleteDialogVisible = false }
        case .deleteConfirmed:
            await deleteTrack()
        }
    }

    private func load(_ trackId: String) async {
        self.trackId = trackId
        do {
            // 동 이름은 번들 `korea_region_hierarchy.json`에서 온다 — 번들을 읽는 건 Swift 몫이라
            // 여기서 꺼내 넘긴다(`RunvealDongOverlayLoader`와 같은 규칙).
            let hierarchy = (try? RunvealBundleAsset.text(RunvealBundleAsset.koreaRegionHierarchy)) ?? ""
            let data = try await IosRecordDetail.shared.load(trackId: trackId, regionHierarchyJson: hierarchy)
            guard let data else {
                setState { _ in .notFound }
                sendEffect(.navigateBack)
                return
            }
            setState { _ in .ready(RecordDetailReady(data: data)) }
        } catch {
            // 읽다 실패해도 빈 화면에 머물게 두지 않는다 — 목록으로 돌려보낸다.
            print("[RecordDetail] 기록을 못 읽었다: \(error)")
            setState { _ in .notFound }
            sendEffect(.navigateBack)
        }
    }

    /// 이름을 바꾸고 화면을 다시 읽는다 — 상단 제목이 바로 갈린다. 공백만 들어오면 아무것도 하지
    /// 않는다(시트의 "저장" 버튼도 같은 조건으로 꺼진다).
    private func rename(_ name: String) async {
        guard let trackId else { return }
        updateReady { $0.isRenameSheetVisible = false }
        do {
            let changed = try await IosRecordDetail.shared.rename(trackId: trackId, name: name)
            if changed.boolValue {
                await load(trackId)
            }
        } catch {
            print("[RecordDetail] 이름 수정 실패: \(error)")
        }
    }

    /// 저장돼 있는 GPX를 공유 시트로 넘긴다. **GPX를 다시 만들지 않는다** — 러닝을 저장할 때 이미
    /// 디스크에 쓰여 있고([TrackLocalStore.saveTrack]), 여기서는 읽어서 사람이 읽는 이름으로
    /// `tmp/`에 복사할 뿐이다.
    ///
    /// 성공했을 때 앱 안에 안내를 띄우지 않는 건 와이어프레임 명시다. 반대로 **내보낼 게 없으면
    /// 반드시 말한다** — 파일이 사라진 기록(앱 데이터가 지워졌거나 옛 빌드에서 넘어온 기록)이
    /// 그런 경우인데, 아무 일도 안 일어나면 메뉴가 고장 난 것처럼 보인다.
    private func exportGpx() async {
        guard let trackId else { return }
        // 디버그 빌드에서만 원본 좌표(raw)를 같이 내보낸다 — 설정 토글을 만들지 않기로 했다.
        // 빌드 종류를 아는 건 Swift뿐이라(Kotlin 쪽엔 그 깃발이 없다) 판단이 여기 있다.
        #if DEBUG
        let includeRaw = true
        #else
        let includeRaw = false
        #endif
        do {
            let files = try await IosRecordDetail.shared.gpxFiles(trackId: trackId, includeRaw: includeRaw)
            guard !files.isEmpty else {
                sendEffect(.showToast(message: TabRecordStrings.exportGpxEmpty))
                return
            }
            // 파일은 있는데 복사가 실패한 경우다 — "없다"와 섞지 않는다.
            let urls = RecordGpxExport.makeFileURLs(files)
            guard !urls.isEmpty else {
                sendEffect(.showToast(message: TabRecordStrings.exportGpxFailed))
                return
            }
            sendEffect(.shareGpx(urls: urls))
        } catch {
            print("[RecordDetail] GPX 내보내기 실패: \(error)")
            sendEffect(.showToast(message: TabRecordStrings.exportGpxFailed))
        }
    }

    private func deleteTrack() async {
        guard let trackId else { return }
        updateReady { $0.isDeleteDialogVisible = false }
        do {
            try await IosRecordDetail.shared.delete(trackId: trackId)
        } catch {
            print("[RecordDetail] 기록 삭제 실패: \(error)")
        }
        sendEffect(.navigateBack)
    }

    /// 준비된 상태일 때만 바꾼다 — 로딩·없음 상태에는 시트도 다이얼로그도 없다.
    private func updateReady(_ change: (inout RecordDetailReady) -> Void) {
        setState { state in
            guard case .ready(var ready) = state else { return state }
            change(&ready)
            return .ready(ready)
        }
    }
}

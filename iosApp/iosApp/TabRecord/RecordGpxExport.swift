import Foundation
import SharedLogic

/// 저장돼 있는 GPX를 공유 시트에 넘길 수 있는 **파일 URL**로 만든다.
///
/// 앱 내부(`Documents/tracks/<UUID>.gpx`) URL을 그대로 넘기면 제일 싸지만, **파일 이름이 받는 쪽에
/// 그대로 보인다** — `id`가 UUID라 사람이 읽을 수 없다. 그래서 사람이 읽는 이름으로 `tmp/`에
/// 복사하고 그 URL을 넘긴다. 이름은 Kotlin이 정한다([RecordGpxFile.fileName]) — 러닝 시각을
/// 아는 쪽이 거기다.
enum RecordGpxExport {

    /// 복사본을 모아 두는 자리. 한 폴더에 몰아야 통째로 비울 수 있다.
    private static var directory: URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("gpx-export", isDirectory: true)
    }

    /// 내보낼 파일들을 `tmp/`에 쓰고 URL을 돌려준다. 쓸 게 없으면 빈 배열이다.
    ///
    /// **지난 복사본은 쓰기 전에 지운다.** 공유 시트가 끝나는 걸 기다렸다가 지우는 방법도 있지만,
    /// 그 콜백은 사용자가 앱을 죽이면 오지 않아서 파일이 남는다. 다음 내보내기 직전에 비우면 그
    /// 경우에도 정리되고(OS도 `tmp/`를 알아서 비운다), 같은 러닝을 두 번 내보낼 때 이름이 겹쳐
    /// 이상한 복사본이 생기는 일도 없다.
    static func makeFileURLs(_ files: [RecordGpxFile]) -> [URL] {
        guard !files.isEmpty else { return [] }

        let manager = FileManager.default
        try? manager.removeItem(at: directory)
        do {
            try manager.createDirectory(at: directory, withIntermediateDirectories: true)
        } catch {
            print("[RecordGpx] 내보낼 자리를 못 만들었다: \(error)")
            return []
        }

        return files.compactMap { file in
            let url = directory.appendingPathComponent(file.fileName)
            do {
                try file.gpx.write(to: url, atomically: true, encoding: .utf8)
                return url
            } catch {
                print("[RecordGpx] \(file.fileName)을 못 썼다: \(error)")
                return nil
            }
        }
    }
}

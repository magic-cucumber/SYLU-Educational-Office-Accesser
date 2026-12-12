import ImageIO
import Photos
import SwiftUI
import UIKit
import UniformTypeIdentifiers

final class ShareViewController: UIViewController {
    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground
        let items = extensionContext?.inputItems as? [NSExtensionItem] ?? []
        let provider = items.flatMap { $0.attachments ?? [] }.first {
            $0.hasItemConformingToTypeIdentifier(UTType.image.identifier)
        }
        let host = UIHostingController(rootView: SharePreview(provider: provider) { [weak self] in
            self?.extensionContext?.completeRequest(returningItems: [])
        })
        addChild(host)
        host.view.frame = view.bounds
        host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(host.view)
        host.didMove(toParent: self)
    }
}

private struct Profile: Decodable {
    let name: String
    let id: String

    static func load() -> Profile? {
        guard let group = FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: "group.top.kagg886.eoa.ios.shared"
        ), let data = try? Data(contentsOf: group.appendingPathComponent("share_profile.json"))
        else { return nil }
        return try? JSONDecoder().decode(Self.self, from: data)
    }
}

private struct SpecialFolderShape: Shape {
    func path(in rect: CGRect) -> Path {
        let r = min(14, rect.height / 2, rect.width / 2)
        let w = rect.width, h = rect.height
        var path = Path()
        path.move(to: CGPoint(x: 0, y: r))
        path.addArc(center: CGPoint(x: r, y: r), radius: r,
                    startAngle: .degrees(180), endAngle: .degrees(270), clockwise: false)
        path.addArc(center: CGPoint(x: w - r, y: r), radius: r,
                    startAngle: .degrees(270), endAngle: .degrees(360), clockwise: false)
        path.addArc(center: CGPoint(x: w + r, y: h - r), radius: r,
                    startAngle: .degrees(180), endAngle: .degrees(90), clockwise: true)
        path.addArc(center: CGPoint(x: -r, y: h - r), radius: r,
                    startAngle: .degrees(90), endAngle: .degrees(0), clockwise: true)
        path.closeSubpath()
        return path
    }
}

private struct Cover: View {
    let image: UIImage
    let profile: Profile?

    var body: some View {
        Image(uiImage: image)
            .resizable()
            .scaledToFit()
            .accessibilityLabel("分享图片")
            .overlay(alignment: .bottom) {
                VStack(spacing: 2) {
                    if let profile {
                        Text(profile.id)
                        Text(profile.name)
                    } else {
                        Text("请先登录 SYLU-EOA 然后再进行预览。")
                    }
                }
                .multilineTextAlignment(.center)
                .font(.caption.weight(.medium))
                .foregroundStyle(.primary)
                .padding(8)
                .background(Color(uiColor: .systemBackground), in: SpecialFolderShape())
                .padding(.horizontal, 16)
            }
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .background(Color(uiColor: .systemBackground))
    }
}

private extension View {
    @ViewBuilder func floatingControl() -> some View {
        if #available(iOS 26.0, *) {
            self.glassEffect(.regular.interactive(), in: Capsule())
        } else {
            self.background(.ultraThinMaterial, in: Capsule())
        }
    }
}

private struct SharePreview: View {
    let provider: NSItemProvider?
    let close: () -> Void
    private let profile = Profile.load()
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var image: UIImage?
    @State private var loadFailed = false
    @State private var previewSize = CGSize.zero
    @State private var saving = false
    @State private var saved = false
    @State private var photoPermissionDenied = false
    @State private var failure: String?

    var body: some View {
        VStack(spacing: 16) {
            Text("效果预览")
                .font(.headline)
                .frame(maxWidth: .infinity, minHeight: 44)
                .overlay(alignment: .trailing) {
                    Button(action: close) {
                        Image(systemName: "xmark").frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("关闭")
                    .floatingControl()
                    .disabled(saving)
                }
            GeometryReader { proxy in
                ZStack {
                    if let image {
                        let ratio = min(proxy.size.width / image.size.width, proxy.size.height / image.size.height)
                        let size = CGSize(width: image.size.width * ratio, height: image.size.height * ratio)
                        Cover(image: image, profile: profile)
                            .frame(width: size.width, height: size.height)
                            .onGeometryChange(for: CGSize.self) { $0.size } action: { previewSize = $0 }
                    } else if loadFailed {
                        Label("无法读取图片", systemImage: "exclamationmark.triangle")
                    } else {
                        ProgressView("正在读取图片")
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            Button {
                if let image { Task { await save(image) } }
            } label: {
                Group {
                    if saving {
                        ProgressView("正在保存")
                    } else {
                        Label("保存到相册", systemImage: "square.and.arrow.down")
                    }
                }
                .padding(.horizontal, 24)
                .frame(minHeight: 48)
            }
            .floatingControl()
            .disabled(image == nil || previewSize == .zero || saving)
        }
        .padding()
        .onAppear(perform: load)
        .alert("已保存到相册", isPresented: $saved) {
            Button("完成", action: close)
        }
        .alert("需要照片权限", isPresented: $photoPermissionDenied) {
            Button("知道了", role: .cancel) {}
        } message: {
            Text("请前往「设置」→「隐私与安全性」→「照片」→「SYLU-EOA」，允许添加照片后再试。")
        }
        .alert("保存失败", isPresented: Binding(get: { failure != nil }, set: { if !$0 { failure = nil } })) {
            Button("好", role: .cancel) {}
        } message: {
            Text(failure ?? "")
        }
    }

    private func load() {
        guard let provider else { loadFailed = true; return }
        provider.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { url, _ in
            // 文件仅在回调内有效，直接采样以避免解码原尺寸位图。
            let options: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: 2048,
                kCGImageSourceShouldCacheImmediately: true
            ]
            let thumbnail = url.flatMap { CGImageSourceCreateWithURL($0 as CFURL, nil) }
                .flatMap { CGImageSourceCreateThumbnailAtIndex($0, 0, options as CFDictionary) }
            DispatchQueue.main.async {
                if let thumbnail { image = UIImage(cgImage: thumbnail) }
                else { loadFailed = true }
            }
        }
    }

    @MainActor private func save(_ image: UIImage) async {
        guard !saving else { return }
        saving = true
        defer { saving = false }
        let authorization = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
        switch authorization {
        case .authorized, .limited:
            break
        case .denied:
            photoPermissionDenied = true
            return
        case .restricted:
            failure = "照片访问受系统限制，无法保存图片。"
            return
        default:
            failure = "未能获取照片权限，请重试。"
            return
        }
        let scale = image.size.width / previewSize.width
        let renderer = ImageRenderer(content: Cover(image: image, profile: profile)
            .frame(width: previewSize.width, height: previewSize.height)
            .environment(\.colorScheme, scheme)
            .environment(\.dynamicTypeSize, typeSize))
        renderer.scale = scale
        guard let result = renderer.uiImage else { failure = "无法生成图片。"; return }
        do {
            try await PHPhotoLibrary.shared().performChanges {
                PHAssetChangeRequest.creationRequestForAsset(from: result)
            }
            saved = true
        } catch {
            failure = error.localizedDescription
        }
    }
}

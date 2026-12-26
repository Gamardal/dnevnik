import SwiftUI
import WebKit

struct GosuslugiAuthSheet: View {
    @Environment(\.dismiss) private var dismiss
    let region: RegionConfig
    let customServerUrl: String
    let onAuthenticated: (AuthSession) -> Void

    @State private var currentURLString: String = ""

    private var startURL: URL {
        let raw: String
        if region.requiresServerUrl, !customServerUrl.trimmingCharacters(in: .whitespaces).isEmpty {
            let trimmed = customServerUrl.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
            raw = "\(trimmed)/esia/login"
        } else {
            raw = region.gosuslugiAuthUrl
        }
        return URL(string: raw) ?? URL(string: region.portalUrl)!
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Text("Войдите через Госуслуги — после перенаправления в дневник сессия сохранится автоматически.")
                    .font(.caption)
                    .foregroundStyle(.blue)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .frame(maxWidth: .infinity)
                    .background(Color.blue.opacity(0.08))

                GosuslugiWebView(
                    url: startURL,
                    callbackPatterns: region.callbackUrlPatterns,
                    onURLChange: { currentURLString = $0 },
                    onCapture: { token, cookies in
                        completeAuth(token: token, cookies: cookies)
                    }
                )

                Button {
                    WKWebsiteDataStore.default().httpCookieStore.getAllCookies { cookies in
                        let cookieHeader = cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
                        DispatchQueue.main.async {
                            completeAuth(token: nil, cookies: cookieHeader.isEmpty ? nil : cookieHeader)
                        }
                    }
                } label: {
                    Label("Я уже вошёл в дневник", systemImage: "checkmark.circle")
                        .font(.subheadline.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                }
                .buttonStyle(.borderedProminent)
                .padding()
            }
            .navigationTitle(hostTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Закрыть") { dismiss() }
                }
            }
        }
    }

    private var hostTitle: String {
        URL(string: currentURLString)?.host ?? "esia.gosuslugi.ru"
    }

    private func completeAuth(token: String?, cookies: String?) {
        let session = AuthSession(
            systemId: region.id,
            regionName: region.name,
            serverUrl: customServerUrl.isEmpty ? region.portalUrl : customServerUrl,
            accessToken: token,
            cookies: cookies,
            studentName: "Ученик (Госуслуги)",
            schoolName: region.name,
            className: "Профиль ЕСИА",
            isDemo: false
        )
        onAuthenticated(session)
    }
}

private struct GosuslugiWebView: UIViewRepresentable {
    let url: URL
    let callbackPatterns: [String]
    let onURLChange: (String) -> Void
    let onCapture: (String?, String?) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.navigationDelegate = context.coordinator
        webView.load(URLRequest(url: url))
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    final class Coordinator: NSObject, WKNavigationDelegate {
        private let parent: GosuslugiWebView
        private var captured = false

        init(_ parent: GosuslugiWebView) {
            self.parent = parent
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            guard let urlString = webView.url?.absoluteString else { return }
            parent.onURLChange(urlString)

            let urlToken = extractToken(from: urlString)
            let matched = urlToken != nil || parent.callbackPatterns.contains {
                urlString.localizedCaseInsensitiveContains($0)
            }
            if !matched {
                if urlString.localizedCaseInsensitiveContains("dnevnik.ru") || urlString.localizedCaseInsensitiveContains("invalid_scope") {
                    webView.evaluateJavaScript(
                        "(function(){ var t = (document.body && document.body.innerText) || ''; if(t.indexOf('не разрешенные') !== -1 || t.indexOf('неразрешенные') !== -1 || t.indexOf('не разрешённые') !== -1){ window.location.href='https://dnevnik.ru/userfeed'; } })();"
                    )
                }
                return
            }
            guard !captured else { return }
            captured = true

            webView.configuration.websiteDataStore.httpCookieStore.getAllCookies { cookies in
                let cookieHeader = cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
                webView.evaluateJavaScript("localStorage.getItem('access_token') || localStorage.getItem('token') || ''") { result, _ in
                    let jsToken = result as? String
                    let finalToken = urlToken ?? (jsToken?.isEmpty == true ? nil : jsToken)
                    DispatchQueue.main.async {
                        self.parent.onCapture(finalToken, cookieHeader.isEmpty ? nil : cookieHeader)
                    }
                }
            }
        }

        private func extractToken(from urlString: String) -> String? {
            guard let range = urlString.range(of: "access_token=") else { return nil }
            let after = urlString[range.upperBound...]
            let token = after.split(separator: "&").first.map(String.init)
            return token?.removingPercentEncoding
        }
    }
}

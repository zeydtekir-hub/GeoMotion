import AmApp
import SwiftUI

struct ReportDialog: View {
    let kind: String
    var live = true
    let close: () -> Void

    var body: some View {
        AppDialog(cancel: close, title: { Text(verbatim: tr(R.report_title)) }, content: {
            label(tr(R.report_copied), 14, Am.Navy).lineSpacing(3).wide(.leading).multilineTextAlignment(.leading)
        }, buttons: { DialogPill(tr(R.action_close), action: close) })
        .onAppear { UIPasteboard.general.string = ReportSheetKt.reportDetails(context: Desk.shared.context, summary: kind, live: live) }
    }
}

struct CrashReportDialog: View {
    let log: CrashRow
    let close: () -> Void
    @State private var detail: String?

    var body: some View {
        ZStack { if let detail { ReportDialog(kind: "\(log.sentence)\n\n\(detail)", live: false, close: close) } }
            .task { detail = (try? await SettingsHostKt.crashDetail(entry: log.entry)) ?? "" }
    }
}

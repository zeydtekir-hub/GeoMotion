import SwiftUI
import UIKit

enum MapCredit {
    static let text = "© MapTiler © OpenStreetMap contributors"

    static func picture(width: Int, height: Int) -> Data? {
        let size = CGSize(width: width, height: height)
        let short = min(size.width, size.height)
        let gap = short * 0.02, pad = short * 0.008, line = short * 0.034
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = false
        return UIGraphicsImageRenderer(size: size, format: format).pngData { _ in
            func plate(_ frame: CGRect) {
                UIColor.white.withAlphaComponent(0.8).setFill()
                UIBezierPath(roundedRect: frame, cornerRadius: pad).fill()
            }
            if let logo = UIImage(named: "MapTilerLogo") {
                let frame = CGRect(x: gap, y: size.height - gap - line - pad * 2, width: line * logo.size.width / logo.size.height + pad * 2, height: line + pad * 2)
                plate(frame)
                logo.draw(in: frame.insetBy(dx: pad, dy: pad))
            }
            let words = NSAttributedString(string: text, attributes: [.font: UIFont.systemFont(ofSize: short * 0.022), .foregroundColor: UIColor.black])
            let space = words.size()
            let frame = CGRect(x: size.width - gap - space.width - pad * 2, y: size.height - gap - space.height - pad * 2, width: space.width + pad * 2, height: space.height + pad * 2)
            plate(frame)
            words.draw(at: CGPoint(x: frame.minX + pad, y: frame.minY + pad))
        }
    }
}

struct MapCreditBar: View {
    var body: some View {
        HStack(alignment: .top) {
            Link(destination: URL(string: "https://www.maptiler.com")!) { Image("MapTilerLogo").padding(4).background(.white.opacity(0.8), in: RoundedRectangle(cornerRadius: 4)) }
                .accessibilityLabel("MapTiler")
            Spacer(minLength: 4)
            HStack(spacing: 4) {
                Link("© MapTiler", destination: URL(string: "https://www.maptiler.com/copyright/")!)
                Link("© OpenStreetMap contributors", destination: URL(string: "https://www.openstreetmap.org/copyright")!)
            }
            .font(.system(size: 9)).foregroundStyle(.black).tint(.black).lineLimit(1).minimumScaleFactor(0.7)
            .padding(4).background(.white.opacity(0.8), in: RoundedRectangle(cornerRadius: 4))
        }
        .padding(6)
    }
}

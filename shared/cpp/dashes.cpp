#include "dashes.h"
#include "drawing.h"

#include <algorithm>
#include <cmath>
#include <deque>
#include <mutex>
#include <optional>

#include "include/core/SkContourMeasure.h"
#include "include/core/SkPathBuilder.h"

namespace am {
namespace {

constexpr int kMostDashes = 20000, kKeptPoints = 2000;
constexpr size_t kKept = 8;
constexpr float kLongest = 100000, kDot = 0.1f;

float Bounded(const Anim& a, float t, float fallback, float lowest) {
    const float v = a.get(0, t, fallback);
    return std::isfinite(v) ? std::clamp(v, lowest, kLongest) : fallback;
}

bool Fixed(const Anim& a) { return a.keys.empty() && a.links.empty(); }

bool KeepsLength(const Layer& l) {
    return l.parent == 0 && !l.projected && !l.keyedPoints && !l.effect("absent.drawingprogress") &&
           Fixed(l.scale) && Fixed(l.stroke.size) && Fixed(l.stroke.dash) && Fixed(l.stroke.gap) &&
           std::none_of(l.effects.begin(), l.effects.end(), [](const LayerEffect& e) { return !e.hidden && MotionEffect(e.id); });
}

SkPath Cut(const SkPath& path, const Dashes& asked) {
    std::vector<sk_sp<SkContourMeasure>> contours;
    SkContourMeasureIter each(path, false);
    float total = 0;
    while (sk_sp<SkContourMeasure> contour = each.next()) {
        total += contour->length();
        contours.push_back(std::move(contour));
    }
    const Dashes dashes = asked.within(total, kMostDashes);
    SkPathBuilder out(path.getFillType());
    for (const auto& contour : contours) {
        const float length = contour->length();
        for (const Dash& d : dashes.along(length, contour->isClosed(), contour == contours.front())) {
            SkPoint p;
            SkVector way;
            if (d.length < kDot) {
                if (!contour->getPosTan(d.from, &p, &way)) continue;
                out.moveTo(p - way * (kDot / 2)).lineTo(p + way * (kDot / 2));
                continue;
            }
            const float end = d.from + d.length;
            contour->getSegment(d.from, std::min(end, length), &out, true);
            if (end > length) contour->getSegment(0, end - length, &out, false);
        }
    }
    return out.detach();
}

}

Dashes Dashes::within(float total, int most) const {
    Dashes out = *this;
    const float widen = total / period / (float)most;
    if (!(widen > 1)) return out;
    out.period *= widen;
    out.ink = ink > 0 ? (ink + cap) * widen - cap : 0;
    return out;
}

std::vector<Dash> Dashes::along(float length, bool closed, bool first) const {
    std::vector<Dash> out;
    if (!(length > 0) || !std::isfinite(length)) return out;
    const bool ring = fitted && closed;
    const int repeats = ring ? std::max(1, (int)std::lround(length / period)) : 0;
    const float step = ring ? length / repeats : period;
    const float dash = ink > 0 ? std::max((ink + cap) * step / period - cap, 0.0f) : 0;
    float start = std::fmod(shift - (first ? trimmed : 0), step);
    if (start > 0) start -= step;
    for (int k = 0; ring ? k < repeats : start + k * step <= length; k++) {
        const float from = start + k * step;
        if (ring) out.push_back({from < 0 ? from + length : from, dash});
        else if (from + dash >= 0) out.push_back({std::max(from, 0.0f), std::min(from + dash, length) - std::max(from, 0.0f)});
    }
    return out;
}

bool Dotted(const Layer& l) { return l.stroke.line == "dotted"; }

bool Dashed(const Layer& l) { return Dotted(l) || l.stroke.line == "dashed"; }

Dashes DashesOf(const Layer& l, float width, float t, bool capped) {
    Dashes out;
    out.cap = capped ? width : 0;
    const float dash = Dotted(l) ? 0 : Bounded(l.stroke.dash, t, 16, 0), gap = Bounded(l.stroke.gap, t, 12, 0);
    out.ink = std::max(dash - out.cap, 0.0f);
    out.period = std::max(out.ink + out.cap + gap, 0.25f);
    const float shift = l.stroke.dashOffset.get(0, t, 0);
    out.shift = std::isfinite(shift) ? shift : 0;
    out.fitted = KeepsLength(l);
    return out;
}

SkPath DashedPath(const SkPath& path, const Dashes& d) {
    if (path.countPoints() < kKeptPoints) return Cut(path, d);
    struct Kept {
        uint64_t source;
        Dashes look;
        std::optional<SkPath> cut;
    };
    static std::mutex lock;
    static std::deque<Kept> kept;
    const auto find = [&] {
        return std::find_if(kept.begin(), kept.end(), [&](const Kept& k) {
            return k.source == path.getGenerationID() && k.look.ink == d.ink && k.look.cap == d.cap && k.look.period == d.period &&
                   k.look.shift == d.shift && k.look.trimmed == d.trimmed && k.look.fitted == d.fitted;
        });
    };
    bool seen = false;
    {
        const std::lock_guard<std::mutex> hold(lock);
        if (const auto it = find(); it != kept.end()) {
            if (it->cut) return *it->cut;
            seen = true;
        } else {
            kept.push_front({path.getGenerationID(), d, std::nullopt});
            if (kept.size() > kKept) kept.pop_back();
        }
    }
    SkPath cut = Cut(path, d);
    if (!seen) return cut.makeIsVolatile(true);
    const std::lock_guard<std::mutex> hold(lock);
    if (const auto it = find(); it != kept.end()) it->cut = cut;
    return cut;
}

}

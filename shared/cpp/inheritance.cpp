#include "scene.h"

#include <algorithm>
#include <cmath>
#include <cstdlib>

namespace am {
namespace {

constexpr size_t kMaxFades = 16;
constexpr float kLeastBase = 1e-3f;

float FadeTime(const ParentFade& f, double timeMs) {
    return f.endTime > f.startTime ? (float)((timeMs - f.startTime) / (f.endTime - f.startTime)) : 0.0f;
}

bool Holds(const std::string& parts, const char* name) { return parts.find(name) != std::string::npos; }

}

Inheritance ParseInheritance(const std::string& parts, const std::string& opacityBase) {
    Inheritance out;
    if (!parts.empty()) out = {Holds(parts, "position"), Holds(parts, "rotation"), Holds(parts, "scale"), Holds(parts, "opacity"), 1};
    const float base = opacityBase.empty() ? 1 : strtof(opacityBase.c_str(), nullptr);
    if (std::isfinite(base) && base > kLeastBase) out.opacityBase = base;
    return out;
}

void LinkParentFades(std::vector<Layer>& layers) {
    for (Layer& l : layers) {
        l.fades.clear();
        const Layer* child = &l;
        while (child->inherits.opacity && child->parent != 0 && l.fades.size() < kMaxFades) {
            const auto parent = std::find_if(layers.begin(), layers.end(), [&](const Layer& p) { return p.id == child->parent; });
            if (parent == layers.end() || &*parent == &l || &*parent == child) break;
            l.fades.push_back({parent->opacity, parent->startTime, parent->endTime, child->inherits.opacityBase});
            child = &*parent;
        }
    }
}

float InheritedOpacity(const Layer& l, double timeMs) {
    float opacity = 1;
    for (const ParentFade& f : l.fades) opacity *= std::max(0.0f, f.opacity.get(0, FadeTime(f, timeMs), 1)) / f.base;
    return opacity;
}

bool SteadyFades(const Layer& l, double fromMs, double toMs) {
    return std::all_of(l.fades.begin(), l.fades.end(), [&](const ParentFade& f) { return f.opacity.steady(FadeTime(f, fromMs), FadeTime(f, toMs)); });
}

}

#pragma once

#include <vector>

#include "scene.h"

namespace am {

struct Dash {
    float from, length;
};

struct Dashes {
    float ink = 0, cap = 0, period = 1, shift = 0, trimmed = 0;
    bool fitted = false;

    Dashes within(float total, int most) const;
    std::vector<Dash> along(float length, bool closed, bool first) const;
};

bool Dashed(const Layer& layer);
bool Dotted(const Layer& layer);
Dashes DashesOf(const Layer& layer, float width, float t, bool capped);
SkPath DashedPath(const SkPath& path, const Dashes& dashes);

}

// SPDX-License-Identifier: GPL-2.0-or-later
#include "frontend.cpp"

#include <cassert>
#include <cstdio>

int main(int argc, char** argv) {
    assert(argc == 4);
    for (int attempt = 0; attempt < 2; ++attempt) {
        assert(openCore(argv[1], argv[2], argv[3]));
        bool blue = false;
        bool audible = false;
        for (int frame = 0; frame < 360; ++frame) {
            assert(stepCore());
            if (!session.pixels.empty()) {
                const auto color = session.pixels[session.pixels.size() / 2];
                blue |= ((color & 0x0000ffu) > 80 && (color & 0x00ffff00u) == 0);
            }
            audible |= std::any_of(session.samples.begin(),
                session.samples.begin() + session.sampleCount, [](int16_t sample) { return sample != 0; });
            if (blue && audible) break;
        }
        assert(blue && audible);
        std::fprintf(stderr, "Video geometry %ux%u display aspect %f\n", session.width, session.height, session.aspect);
        assert(session.aspect > 1.2f && session.aspect < 1.5f);
        setKey(RETROK_RIGHT, true, 0);
        bool green = false;
        for (int frame = 0; frame < 120; ++frame) {
            assert(stepCore());
            const auto color = session.pixels[session.pixels.size() / 2];
            green |= ((color & 0x00ff00u) > 0x005000u && (color & 0x00ff00ffu) == 0);
            if (green) break;
        }
        assert(green);
        resetKeys();
        setKey(RETROK_ESCAPE, true, 27);
        for (int frame = 0; frame < 120 && stepCore(); ++frame) {}
        assert(session.shutdown);
        closeCore();
        assert(!stepCore() && session.pixels.empty());
        std::puts("DOS boot, VGA output, nonzero audio, keyboard response and shutdown verified.");
    }
}

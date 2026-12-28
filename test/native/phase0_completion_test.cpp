#include "phase0_completion.h"

#include <assert.h>

int main() {
    constexpr int64_t second = 1000000;
    assert(phase0_completion_result(false, 600, true, 30 * second,
                                    29 * second, 30) == 0);
    assert(phase0_completion_result(false, 100, true, 30 * second,
                                    4 * second, 30) == -9);
    assert(phase0_completion_result(false, 600, true, 10 * second,
                                    29 * second, 30) == -9);
    assert(phase0_completion_result(false, 0, false, 0, 0, 30) == -8);
    assert(phase0_completion_result(false, 600, false, 30 * second,
                                    29 * second, 30) == -2);
    assert(phase0_completion_result(true, 100, true, 30 * second,
                                    29 * second, 30) == -4);
}

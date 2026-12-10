#ifndef VOIP_DECODER_TEST_FIXTURES_H
#define VOIP_DECODER_TEST_FIXTURES_H

#include <cstdint>
#include <cstdio>
#include <string>
#include <vector>

namespace voip_decoder_test {

// The directory populated by make_fixtures.py.
std::string &fixturesDir();

inline std::vector<uint8_t> readFixture(std::string const &name) {
    std::vector<uint8_t> result;
    FILE *file = std::fopen((fixturesDir() + "/" + name).c_str(), "rb");
    if (!file) {
        return result;
    }
    uint8_t buffer[65536];
    size_t read = 0;
    while ((read = std::fread(buffer, 1, sizeof(buffer), file)) > 0) {
        result.insert(result.end(), buffer, buffer + read);
    }
    std::fclose(file);
    return result;
}

inline std::vector<int16_t> readFixtureSamples(std::string const &name) {
    const auto bytes = readFixture(name);
    std::vector<int16_t> samples(bytes.size() / 2);
    for (size_t i = 0; i < samples.size(); i++) {
        samples[i] = (int16_t)(bytes[i * 2] | (bytes[i * 2 + 1] << 8));
    }
    return samples;
}

} // namespace voip_decoder_test

#endif

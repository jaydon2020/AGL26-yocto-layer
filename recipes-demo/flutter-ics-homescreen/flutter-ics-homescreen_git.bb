SUMMARY = "AGL ICS Flutter Homescreen"
DESCRIPTION = "Demo Flutter homescreen for Automotive Grade Linux by ICS."
HOMEPAGE = "https://github.com/jaydon2020/flutter-ics-homescreen"
SECTION = "graphics"

LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=3b83ef96387f14655fc854ddc3c6bd57"

SRC_URI = "git://github.com/jaydon2020/flutter-ics-homescreen.git;protocol=https;branch=AGL-Pairing-UI \
           file://ics-homescreen.toml \
           file://flutter-ics-homescreen.service \
           file://flutter-ics-homescreen.env \
           file://kuksa.toml \
           file://flutter-ics-homescreen.token \
           file://radio-presets.toml \
           file://flutter-ics-homescreen.toml.kvm-tradeshow \
           file://kvm.conf \
"
SRCREV = "ec659cf6df2e37f00b642ed0771bc81602bab6e2"

PUBSPEC_APPNAME = "flutter_ics_homescreen"

inherit flutter-app systemd update-alternatives

DEPENDS += "cmake-native ninja-native pkgconfig-native systemd clang-cross-${TARGET_ARCH} compiler-rt libcxx lld-native"
DEPENDS:append = "${@' compiler-rt-sanitizers' if d.getVar('BLUEZ_NATIVE_ASAN') == '1' else ''}"

TC_CXX_RUNTIME = "llvm"
PREFERRED_PROVIDER_llvm = "clang"
PREFERRED_PROVIDER_llvm-native = "clang-native"
PREFERRED_PROVIDER_libgcc = "compiler-rt"
LIBCPLUSPLUS = "-stdlib=libc++"
BLUEZ_NATIVE_CC = "${STAGING_BINDIR_TOOLCHAIN}/${HOST_PREFIX}clang"
BLUEZ_NATIVE_CXX = "${STAGING_BINDIR_TOOLCHAIN}/${HOST_PREFIX}clang++"
BLUEZ_NATIVE_TARGET_FLAGS = "${HOST_CC_ARCH}${TOOLCHAIN_OPTIONS}"
BLUEZ_NATIVE_CFLAGS = "${@d.getVar('CFLAGS').replace('-fcanon-prefix-map', '')}"
BLUEZ_NATIVE_CXXFLAGS = "${@d.getVar('CXXFLAGS').replace('-fcanon-prefix-map', '')}"

FLUTTER_TARGET_PLATFORM = "${@{'aarch64': 'linux-arm64', 'x86_64': 'linux-x64'}.get(d.getVar('TARGET_ARCH'), 'linux-' + d.getVar('TARGET_ARCH'))}"
FLUTTER_BUILD_ARGS = "bundle --target-platform=${FLUTTER_TARGET_PLATFORM}"

APP_CONFIG = "ics-homescreen.toml"

PUBSPEC_IGNORE_LOCKFILE = "1"

export SKIP_NATIVE_BUILD = "1"

BLUEZ_NATIVE_LIB = "libbluez_nc.so"
BLUEZ_NATIVE_LIBDIR = "${S}/packages/bluez_native/lib"
BLUEZ_NATIVE_ASAN ?= "0"
BLUEZ_NATIVE_ASAN_FLAGS = "${@'-fsanitize=address -fno-omit-frame-pointer -g' if d.getVar('BLUEZ_NATIVE_ASAN') == '1' else ''}"
BLUEZ_NATIVE_ASAN_LDFLAGS = "${@'-fsanitize=address' if d.getVar('BLUEZ_NATIVE_ASAN') == '1' else ''}"
BLUEZ_NATIVE_ASAN_ARCH = "${@{'aarch64': 'aarch64', 'x86_64': 'x86_64'}.get(d.getVar('TARGET_ARCH'), d.getVar('TARGET_ARCH'))}"
BLUEZ_NATIVE_CLANG_VERSION ?= "22.1.3"
BLUEZ_NATIVE_ASAN_PRELOAD ?= "/usr/lib/clang/${BLUEZ_NATIVE_CLANG_VERSION}/lib/linux/libclang_rt.asan-${BLUEZ_NATIVE_ASAN_ARCH}.so"

SYSTEMD_SERVICE:${PN} = "flutter-ics-homescreen.service"

do_disable_bluez_native_hook() {
    rm -rf ${S}/packages/bluez_native/hook
}
addtask disable_bluez_native_hook after do_patch before do_archive_pub_cache

# Disable the background animation on all platforms except the Renesas M3/H3 for now
DISABLE_BG_ANIMATION = "-DDISABLE_BKG_ANIMATION=true"
DISABLE_BG_ANIMATION:rcar-gen3 = ""
APP_AOT_EXTRA:append = " ${DISABLE_BG_ANIMATION}"

# Check for agl-offline-voice-agent feature
ENABLE_VOICE_ASSISTANT = "${@bb.utils.contains('EXTRA_IMAGE_FEATURES', 'agl-offline-voice-agent', '-DENABLE_VOICE_ASSISTANT=true', '-DENABLE_VOICE_ASSISTANT=false', d)}"
APP_AOT_EXTRA:append = " ${ENABLE_VOICE_ASSISTANT}"

do_compile_bluez_native() {
    export PKG_CONFIG_PATH="${STAGING_DIR_TARGET}${libdir}/pkgconfig:${STAGING_DIR_TARGET}${datadir}/pkgconfig"
    export PKG_CONFIG_SYSROOT_DIR="${STAGING_DIR_TARGET}"
    export PKG_CONFIG_LIBDIR="${STAGING_DIR_TARGET}${libdir}/pkgconfig:${STAGING_DIR_TARGET}${datadir}/pkgconfig"

    rm -rf ${B}/bluez_native ${BLUEZ_NATIVE_LIBDIR}

    cmake \
        -S ${S}/packages/bluez_native/native \
        -B ${B}/bluez_native \
        -G Ninja \
        -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_C_COMPILER="${BLUEZ_NATIVE_CC}" \
        -DCMAKE_CXX_COMPILER="${BLUEZ_NATIVE_CXX}" \
        -DCMAKE_C_FLAGS="${BLUEZ_NATIVE_TARGET_FLAGS} ${BLUEZ_NATIVE_CFLAGS} ${BLUEZ_NATIVE_ASAN_FLAGS}" \
        -DCMAKE_CXX_FLAGS="${BLUEZ_NATIVE_TARGET_FLAGS} ${BLUEZ_NATIVE_CXXFLAGS} ${LIBCPLUSPLUS} ${BLUEZ_NATIVE_ASAN_FLAGS}" \
        -DCMAKE_SHARED_LINKER_FLAGS="${LDFLAGS} ${LIBCPLUSPLUS} ${BLUEZ_NATIVE_ASAN_LDFLAGS}" \
        -DBUILD_TESTING=OFF \
        -DBLUEZ_HOOK_BUILD=OFF \
        -DCMAKE_SYSTEM_NAME=Linux \
        -DCMAKE_SYSTEM_PROCESSOR=${TARGET_ARCH} \
        -DCMAKE_FIND_ROOT_PATH=${STAGING_DIR_TARGET} \
        -DCMAKE_FIND_ROOT_PATH_MODE_PROGRAM=NEVER \
        -DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=ONLY \
        -DCMAKE_FIND_ROOT_PATH_MODE_LIBRARY=ONLY \
        -DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=ONLY

    cmake --build ${B}/bluez_native --parallel
}
addtask compile_bluez_native after do_compile before do_install
do_compile_bluez_native[depends] += "virtual/libc:do_populate_sysroot systemd:do_populate_sysroot"

do_install:append() {
    install -D -m 0644 ${UNPACKDIR}/${BPN}.service ${D}${systemd_system_unitdir}/${BPN}.service

    install -D -m 0644 ${UNPACKDIR}/kvm.conf ${D}${systemd_system_unitdir}/${BPN}.service.d/kvm.conf

    install -D -m 0644 ${UNPACKDIR}/${APP_CONFIG} ${D}${datadir}/flutter/${BPN}.json

    install -d ${D}${sysconfdir}/xdg/AGL
    install -m 0644 ${UNPACKDIR}/flutter-ics-homescreen.toml.kvm-tradeshow ${D}${sysconfdir}/xdg/AGL/

    # VIS authorization token file for KUKSA.val should ideally not
    # be readable by other users, but currently that's not doable
    # until a packaging/sandboxing/MAC scheme is (re)implemented or
    # something like OAuth is plumbed in as an alternative.
    install -d ${D}${sysconfdir}/xdg/AGL/flutter-ics-homescreen
    install -m 0644 ${UNPACKDIR}/kuksa.toml ${D}${sysconfdir}/xdg/AGL/flutter-ics-homescreen/
    install -m 0644 ${UNPACKDIR}/flutter-ics-homescreen.token ${D}${sysconfdir}/xdg/AGL/flutter-ics-homescreen/
    install -m 0644 ${UNPACKDIR}/radio-presets.toml ${D}${sysconfdir}/xdg/AGL/flutter-ics-homescreen/

    if [ "${BLUEZ_NATIVE_ASAN}" = "1" ]; then
        install -d ${D}${systemd_system_unitdir}/${BPN}.service.d
        printf '%s\n' \
            '[Service]' \
            'Environment="LD_PRELOAD=${BLUEZ_NATIVE_ASAN_PRELOAD}:/usr/lib/librive_text.so"' \
            'Environment="ASAN_OPTIONS=abort_on_error=1:detect_leaks=0:symbolize=1"' \
            > ${D}${systemd_system_unitdir}/${BPN}.service.d/asan.conf
    fi

    for FLUTTER_RUNTIME_MODE in ${FLUTTER_APP_RUNTIME_MODES}; do
        if [ -d ${D}${FLUTTER_INSTALL_DIR}/${FLUTTER_SDK_VERSION}/${FLUTTER_RUNTIME_MODE}/lib ]; then
            install -m 0755 ${BLUEZ_NATIVE_LIBDIR}/${BLUEZ_NATIVE_LIB} \
                ${D}${FLUTTER_INSTALL_DIR}/${FLUTTER_SDK_VERSION}/${FLUTTER_RUNTIME_MODE}/lib/
        fi
    done
}

ALTERNATIVE_LINK_NAME[flutter-ics-homescreen.toml] = "${sysconfdir}/xdg/AGL/flutter-ics-homescreen.toml"

FILES:${PN} += "${datadir} ${sysconfdir}/xdg/AGL ${sysconfdir}/default ${systemd_system_unitdir}/${BPN}.service.d/asan.conf"

INSANE_SKIP:${PN} += "libdir"
INSANE_SKIP:${PN}-dbg += "libdir"

RDEPENDS:${PN} += " \
    flutter-auto \
    agl-flutter-env \
    applaunchd \
"
RDEPENDS:${PN}:append = "${@' compiler-rt-sanitizers' if d.getVar('BLUEZ_NATIVE_ASAN') == '1' else ''}"

# KVM tradeshow demo specific configuration:
# - override radio and mediaplayer backend locations
# - systemd override to add network-online.target dependency
PACKAGE_BEFORE_PN += "${PN}-conf-kvm-tradeshow"
FILES:${PN}-conf-kvm-tradeshow += " \
    ${sysconfdir}/xdg/AGL/flutter-ics-homescreen.toml.kvm-tradeshow \
    ${systemd_system_unitdir}/flutter-ics-homescreen.service.d/kvm.conf \
"
RDEPENDS:${PN}-conf-kvm-tradeshow = "${PN}"
RPROVIDES:${PN}-conf-kvm-tradeshow = "flutter-ics-homescreen.toml"
ALTERNATIVE:${PN}-conf-kvm-tradeshow = "flutter-ics-homescreen.toml"
ALTERNATIVE_TARGET_${PN}-conf-kvm-tradeshow = "${sysconfdir}/xdg/AGL/flutter-ics-homescreen.toml.kvm-tradeshow"
ALTERNATIVE_PRIORITY_${PN}-conf-kvm-tradeshow = "11"

do_compile[network] = "1"

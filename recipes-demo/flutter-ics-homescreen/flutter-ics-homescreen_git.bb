SUMMARY = "AGL ICS Flutter Homescreen"
DESCRIPTION = "Demo Flutter homescreen for Automotive Grade Linux by ICS."
HOMEPAGE = "https://gerrit.automotivelinux.org/gerrit/apps/flutter-ics-homescreen"
SECTION = "graphics"

LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=3b83ef96387f14655fc854ddc3c6bd57"

SRC_URI = "git://github.com/jaydon2020/flutter-ics-homescreen;protocol=https;branch=AGL-Pairing-UI \
           file://ics-homescreen.toml \
           file://flutter-ics-homescreen.service \
           file://flutter-ics-homescreen.env \
           file://kuksa.toml \
           file://flutter-ics-homescreen.token \
           file://radio-presets.toml \
           file://flutter-ics-homescreen.toml.kvm-tradeshow \
           file://kvm.conf \
           file://0001-skip-native-build-hook.patch \
"
SRCREV = "4ba915717b86fcdf22b9e7e34d3d1b5f7712dc4b"

PUBSPEC_APPNAME = "flutter_ics_homescreen"

inherit flutter-app systemd update-alternatives pkgconfig

DEPENDS += " \
    glib-2.0 \
    dbus \
    bluez5 \
    pkgconfig-native \
    cmake-native \
    ninja-native \
"

export SKIP_NATIVE_BUILD = "1"

FLUTTER_BUILD_ARGS = "bundle --target-platform=${@'linux-arm64' if d.getVar('TARGET_ARCH') == 'aarch64' else 'linux-x64'}"

APP_CONFIG = "ics-homescreen.toml"

PUBSPEC_IGNORE_LOCKFILE = "1"

SYSTEMD_SERVICE:${PN} = "flutter-ics-homescreen.service"

# Disable the background animation on all platforms except the Renesas M3/H3 for now
DISABLE_BG_ANIMATION = "-DDISABLE_BKG_ANIMATION=true"
DISABLE_BG_ANIMATION:rcar-gen3 = ""
APP_AOT_EXTRA:append = " ${DISABLE_BG_ANIMATION}"

# Check for agl-offline-voice-agent feature
ENABLE_VOICE_ASSISTANT = "${@bb.utils.contains('EXTRA_IMAGE_FEATURES', 'agl-offline-voice-agent', '-DENABLE_VOICE_ASSISTANT=true', '-DENABLE_VOICE_ASSISTANT=false', d)}"
APP_AOT_EXTRA:append = " ${ENABLE_VOICE_ASSISTANT}"

python do_compile:prepend() {
    import os
    
    def find_in_path(cmd, path_str):
        for p in path_str.split(':'):
            candidate = os.path.join(p, cmd)
            if os.path.exists(candidate) and os.access(candidate, os.X_OK):
                return candidate
        return None

    workdir = d.getVar('WORKDIR')
    bin_dir = os.path.join(workdir, 'bin')
    os.makedirs(bin_dir, exist_ok=True)
    
    original_path = d.getVar('PATH')
    
    # Define wrappers to write for host tools expected by Flutter's compiler discovery
    wrappers = {
        'clang++': 'g++',
        'clang': 'gcc',
        'ar': 'ar',
        'ld': 'ld',
        'as': 'as',
        'objcopy': 'objcopy',
        'strip': 'strip',
    }
    
    for name, target in wrappers.items():
        abs_path = find_in_path(target, original_path)
        if abs_path:
            wrapper_path = os.path.join(bin_dir, name)
            with open(wrapper_path, 'w') as f:
                f.write(f'#!/bin/sh\nexec {abs_path} "$@"\n')
            os.chmod(wrapper_path, 0o755)
        else:
            bb.warn(f"Could not find host tool {target} in PATH")
            
    # Special wrapper for ld.lld (use host ld.lld if available, otherwise fallback to host ld)
    lld_abs = find_in_path('ld.lld', original_path)
    if not lld_abs:
        lld_abs = find_in_path('ld', original_path)
        
    if lld_abs:
        wrapper_path = os.path.join(bin_dir, 'ld.lld')
        with open(wrapper_path, 'w') as f:
            f.write(f'#!/bin/sh\nexec {lld_abs} "$@"\n')
        os.chmod(wrapper_path, 0o755)
            
    # Prepend to PATH
    d.setVar('PATH', f'{bin_dir}:{d.getVar("PATH")}')
}

do_compile_native() {
    export CXX="${CXX} ${CXXFLAGS} ${LDFLAGS}"
    export CC="${CC} ${CFLAGS} ${LDFLAGS}"
    export PKG_CONFIG_PATH="${PKG_CONFIG_DIR}:${PKG_CONFIG_PATH}"

    cd ${S}/packages/bluez_native

    cmake -B build native/ -GNinja \
        -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_SYSROOT=${STAGING_DIR_TARGET}
    cmake --build build --target bluez_nc --parallel ${@oe.utils.parallel_make_argument(d, '-j %d')}
}

addtask do_compile_native before do_compile after do_configure

do_install:append() {
    install -d ${D}${libdir}/flutter-ics-homescreen
    install -m 0755 ${S}/packages/bluez_native/lib/libbluez_nc.so ${D}${libdir}/flutter-ics-homescreen/

    install -D -m 0644 ${UNPACKDIR}/flutter-ics-homescreen.env ${D}${sysconfdir}/default/flutter-ics-homescreen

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
}

ALTERNATIVE_LINK_NAME[flutter-ics-homescreen.toml] = "${sysconfdir}/xdg/AGL/flutter-ics-homescreen.toml"

FILES_SOLIBSDEV = ""
FILES:${PN} += "${datadir} ${sysconfdir}/xdg/AGL ${sysconfdir}/default ${libdir}/flutter-ics-homescreen/libbluez_nc.so"

RDEPENDS:${PN} += " \
    flutter-auto \
    agl-flutter-env \
    applaunchd \
    bluez5 \
"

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

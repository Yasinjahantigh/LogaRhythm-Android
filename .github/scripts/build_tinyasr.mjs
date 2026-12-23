import {
  copyFileSync,
  existsSync,
  mkdirSync,
  readFileSync,
  statSync,
  writeFileSync,
} from 'node:fs';
import { dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { execFileSync } from 'node:child_process';

const COMMIT = '525b2b7746dc7d08d89227741956cae111c31232';
const REPOSITORY = 'https://github.com/dkaraush/tinyasr.git';
const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const BUILD_ROOT = resolve(process.env.TINYASR_BUILD_DIR || join(ROOT, 'build', 'tinyasr-native'));
const SOURCE = join(BUILD_ROOT, 'source');
const TARGET = join(BUILD_ROOT, 'target');
const ANDROID_TARGETS = new Map([
  ['arm64-v8a', 'aarch64-linux-android'],
  ['armeabi-v7a', 'armv7-linux-androideabi'],
  ['x86', 'i686-linux-android'],
  ['x86_64', 'x86_64-linux-android'],
]);

function run(command, args, options = {}) {
  execFileSync(command, args, { stdio: 'inherit', ...options });
}

function output(command, args) {
  return execFileSync(command, args, { encoding: 'utf8' }).trim();
}

function checkoutSource() {
  if (!existsSync(join(SOURCE, '.git'))) {
    mkdirSync(dirname(SOURCE), { recursive: true });
    run('git', ['clone', '--quiet', '--filter=blob:none', '--no-checkout', REPOSITORY, SOURCE]);
  }
  run('git', [
    '-C', SOURCE, 'sparse-checkout', 'set', '--no-cone',
    '/src/', '/include/', '/Cargo.toml', '/LICENSE',
  ]);
  run('git', ['-C', SOURCE, 'checkout', '--force', '--quiet', COMMIT]);
  const actual = output('git', ['-C', SOURCE, 'rev-parse', 'HEAD']);
  if (actual !== COMMIT) throw new Error(`Unexpected TinyASR revision: ${actual}`);
}

function configureCargo(crateType) {
  const manifest = join(SOURCE, 'Cargo.toml');
  let text = readFileSync(manifest, 'utf8');
  text = text
    .replace(/crate-type = \[[^\]]+\]/, `crate-type = ["${crateType}"]`)
    .replace(/^opt-level = .*$/m, 'opt-level = "z"')
    .replace(/^lto = .*$/m, 'lto = "fat"')
    .replace(/^codegen-units = .*$/m, 'codegen-units = 1')
    .replace(/^panic = .*$/m, 'panic = "abort"')
    .replace(/^strip = .*$/m, 'strip = "symbols"');
  writeFileSync(manifest, text);
}

function androidLinker(triple) {
  const sdkRoots = [
    process.env.ANDROID_HOME,
    process.env.ANDROID_SDK_ROOT,
    process.env.LOCALAPPDATA && join(process.env.LOCALAPPDATA, 'Android', 'Sdk'),
  ].filter(Boolean);
  const ndk = [
    ...sdkRoots.map((sdk) => join(sdk, 'ndk', '27.0.12077973')),
    process.env.ANDROID_NDK_HOME,
    process.env.ANDROID_NDK_ROOT,
  ].filter(Boolean).find((path) => {
    const metadata = join(path, 'source.properties');
    return existsSync(metadata)
      && readFileSync(metadata, 'utf8').includes('Pkg.Revision = 27.0.12077973');
  });
  if (!ndk) throw new Error('Android NDK 27.0.12077973 was not found');

  const host = process.platform === 'win32'
    ? 'windows-x86_64'
    : process.platform === 'linux' ? 'linux-x86_64' : 'darwin-x86_64';
  const clangTriple = triple === 'armv7-linux-androideabi'
    ? 'armv7a-linux-androideabi'
    : triple;
  const extension = process.platform === 'win32' ? '.cmd' : '';
  const linker = join(
    ndk, 'toolchains', 'llvm', 'prebuilt', host, 'bin', `${clangTriple}21-clang${extension}`,
  );
  if (!existsSync(linker)) throw new Error(`Android native linker was not found: ${linker}`);
  return linker;
}

function cargoBuild(triple, crateType, rustflags = '') {
  configureCargo(crateType);
  run('rustup', ['target', 'add', triple]);
  const env = {
    ...process.env,
    CARGO_TARGET_DIR: TARGET,
    CARGO_INCREMENTAL: '0',
    RUSTFLAGS: rustflags,
  };
  if ([...ANDROID_TARGETS.values()].includes(triple)) {
    const key = `CARGO_TARGET_${triple.replaceAll(/[^a-zA-Z0-9]/g, '_').toUpperCase()}_LINKER`;
    env[key] = androidLinker(triple);
  }
  if (process.platform === 'win32' && crateType === 'cdylib' && triple.endsWith('-gnu')) {
    env[`CARGO_TARGET_${triple.replaceAll(/[^a-zA-Z0-9]/g, '_').toUpperCase()}_LINKER`] = 'rust-lld';
  }
  run('cargo', [
    'build',
    '--manifest-path', join(SOURCE, 'Cargo.toml'),
    '--release',
    '--features', 'c-api',
    '--target', triple,
  ], { env });
}

function copyArtifact(source, destination) {
  if (!existsSync(source)) throw new Error(`Missing native artifact: ${source}`);
  mkdirSync(dirname(destination), { recursive: true });
  copyFileSync(source, destination);
  console.log(`${relative(ROOT, destination)}: ${statSync(destination).size.toLocaleString()} bytes`);
}

function buildAndroid() {
  for (const [abi, triple] of ANDROID_TARGETS) {
    const rustflags = abi === 'armeabi-v7a' ? '-C target-cpu=cortex-a9' : '';
    cargoBuild(triple, 'staticlib', rustflags);
    copyArtifact(
      join(TARGET, triple, 'release', 'libtinyasr.a'),
      join(ROOT, 'app', 'src', 'main', 'tinyasr-prebuilt', abi, 'libtinyasr.a'),
    );
  }
}

function buildDesktop(platform) {
  const host = output('rustc', ['-vV']).match(/^host: (.+)$/m)?.[1];
  if (!host) throw new Error('Unable to determine the Rust host target');

  let prefix;
  let filename;
  let rustflags = '';
  if (platform === 'windows') {
    if (!host.startsWith('x86_64-pc-windows-')) throw new Error(`Unsupported Windows host: ${host}`);
    prefix = 'win32-x86-64';
    filename = 'tinyasr.dll';
    if (host.endsWith('-msvc')) {
      rustflags = '-C target-feature=+crt-static';
    }
  } else if (platform === 'linux') {
    if (host !== 'x86_64-unknown-linux-gnu') throw new Error(`Unsupported Linux host: ${host}`);
    prefix = 'linux-x86-64';
    filename = 'libtinyasr.so';
  } else if (platform === 'macos') {
    prefix = host === 'aarch64-apple-darwin' ? 'darwin-aarch64' : 'darwin-x86-64';
    filename = 'libtinyasr.dylib';
  } else {
    throw new Error(`Unsupported desktop platform: ${platform}`);
  }

  cargoBuild(host, 'cdylib', rustflags);
  copyArtifact(
    join(TARGET, host, 'release', filename),
    join(ROOT, 'desktop', 'build', 'tinyasr', 'native', prefix, filename),
  );
}

const requested = process.argv.slice(2);
const platforms = requested.length ? requested : ['android'];
const valid = new Set(['android', 'windows', 'linux', 'macos']);
for (const platform of platforms) {
  if (!valid.has(platform)) throw new Error(`Unknown platform: ${platform}`);
}
if (platforms.some((platform) => platform !== 'android' && platform !== ({
  win32: 'windows', linux: 'linux', darwin: 'macos',
}[process.platform]))) {
  throw new Error('Desktop native libraries must be built on their target operating system');
}

checkoutSource();
for (const platform of new Set(platforms)) {
  if (platform === 'android') buildAndroid();
  else buildDesktop(platform);
}

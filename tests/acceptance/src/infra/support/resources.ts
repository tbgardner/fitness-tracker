import { filesUnder, readRepoFile } from './repo';

// Readers for the app's name and icon resources (DES-002 D-9, D-11). Each returns what the repository holds now, so a
// test of a later task compares it with the value that task introduces.

const ANDROID_MANIFEST = ['app', 'src', 'androidMain', 'AndroidManifest.xml'];
const IOS_INFO_PLIST = ['iosApp', 'iosApp', 'Info.plist'];
const INDEX_HTML = ['app', 'src', 'wasmJsMain', 'resources', 'index.html'];

/** `android:label` of the `<application>` element in AndroidManifest.xml. */
export function androidManifestLabel(): string {
  const manifest = readRepoFile(...ANDROID_MANIFEST);
  const application = /<application\b[^>]*>/s.exec(manifest);
  if (!application) throw new Error('AndroidManifest.xml has no <application> element');
  const label = /android:label\s*=\s*"([^"]*)"/.exec(application[0]);
  if (!label) throw new Error('The <application> element has no android:label');
  return label[1];
}

/** `CFBundleDisplayName` in the iOS Info.plist. */
export function iosDisplayName(): string {
  const plist = readRepoFile(...IOS_INFO_PLIST);
  const match = /<key>CFBundleDisplayName<\/key>\s*<string>([^<]*)<\/string>/.exec(plist);
  if (!match) throw new Error('Info.plist has no CFBundleDisplayName');
  return match[1];
}

/** The Android launcher icon files: `ic_launcher*` under the app's Android resources (relative paths). */
export function androidLauncherFiles(): string[] {
  return filesUnder('app/src/androidMain/res', /^ic_launcher.*\.(xml|png|webp)$/);
}

/** The iOS app-icon set files (relative paths): everything in an `AppIcon.appiconset` under `iosApp/iosApp/Assets.xcassets`. */
export function iosAppIconFiles(): string[] {
  return filesUnder('iosApp/iosApp/Assets.xcassets', /.*/).filter((f) => f.includes('.appiconset/'));
}

/** The web favicon files (relative paths): `favicon.*` in the web resources. */
export function faviconFiles(): string[] {
  return filesUnder('app/src/wasmJsMain/resources', /^favicon.*\.(ico|png|svg)$/);
}

export interface IndexHtml {
  title: string | undefined;
  /** `href` of every `<link rel="icon">` or `<link rel="shortcut icon">`. */
  iconLinks: string[];
}

/** The web page's tab title and favicon links, read from index.html. */
export function indexHtml(): IndexHtml {
  const html = readRepoFile(...INDEX_HTML);
  const title = /<title>([^<]*)<\/title>/.exec(html)?.[1];
  const iconLinks = [...html.matchAll(/<link\b[^>]*>/g)]
    .map((m) => m[0])
    .filter((tag) => /rel\s*=\s*"(shortcut )?icon"/.test(tag))
    .map((tag) => /href\s*=\s*"([^"]*)"/.exec(tag)?.[1])
    .filter((href): href is string => href !== undefined);
  return { title, iconLinks };
}

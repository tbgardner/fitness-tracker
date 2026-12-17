import { readRepoFile } from './repo';

// The store ids as the app declares them now, and as .github/store-ids.txt recorded them before PLAN-002 (DES-002 D-9, D-10).

/** The recorded values of `.github/store-ids.txt` (`key=value` lines). */
export function recordedStoreIds(): { androidApplicationId: string | undefined; iosBundleId: string | undefined } {
  const values = new Map<string, string>();
  for (const line of readRepoFile('.github', 'store-ids.txt').split('\n')) {
    const m = /^\s*([\w.]+)\s*=\s*(.*?)\s*$/.exec(line);
    if (m) values.set(m[1], m[2]);
  }
  return { androidApplicationId: values.get('android.applicationId'), iosBundleId: values.get('ios.PRODUCT_BUNDLE_IDENTIFIER') };
}

/** `applicationId` in the Android app's build file. */
export function androidApplicationId(): string | undefined {
  return /applicationId\s*=\s*"([^"]*)"/.exec(readRepoFile('app', 'build.gradle.kts'))?.[1];
}

/** Every `PRODUCT_BUNDLE_IDENTIFIER` of the iOS project (one per build configuration). */
export function iosBundleIds(): string[] {
  const pbx = readRepoFile('iosApp', 'iosApp.xcodeproj', 'project.pbxproj');
  return [...pbx.matchAll(/PRODUCT_BUNDLE_IDENTIFIER\s*=\s*([^;\s]+)\s*;/g)].map((m) => m[1]);
}

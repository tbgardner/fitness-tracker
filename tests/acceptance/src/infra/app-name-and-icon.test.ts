import * as fs from 'fs';
import { readRepoFile, repoPath } from './support/repo';
import {
  androidLauncherFiles,
  androidManifestLabel,
  faviconFiles,
  indexHtml,
  iosAppIconFiles,
  iosDisplayName,
} from './support/resources';

// Infra level (TST-002 levels: infra): the resource assertions for the name and the icon (DES-002 D-9, D-11). Case IDs also
// exist in TST-001, so names start with TST-002.

describe('Name and icon: infra', () => {
  test('TST-002 TC-7.1.1 the app shows the app icon and not the default icon', () => {
    // Android: the launcher icon files exist and the manifest's application uses them (the framework default is no icon).
    expect(androidLauncherFiles().length).toBeGreaterThan(0);
    const application = /<application\b[^>]*>/s.exec(readRepoFile('app', 'src', 'androidMain', 'AndroidManifest.xml'))?.[0] ?? '';
    expect(application).toMatch(/android:icon\s*=\s*"@(mipmap|drawable)\/ic_launcher"/);

    // Not a template default: no launcher file holds the colours of the Android Studio new-project icon.
    for (const file of androidLauncherFiles().filter((f) => f.endsWith('.xml'))) {
      expect([file, /#(FF)?(3DDC84|008577)\b/i.test(readRepoFile(file))]).toEqual([file, false]);
    }

    // iOS: an AppIcon set with its Contents.json and at least one image, selected by the project.
    const iosFiles = iosAppIconFiles().filter((f) => f.includes('/AppIcon.appiconset/'));
    expect(iosFiles.some((f) => f.endsWith('Contents.json'))).toBe(true);
    expect(iosFiles.filter((f) => /\.png$/.test(f)).length).toBeGreaterThan(0);
    expect(readRepoFile('iosApp', 'iosApp.xcodeproj', 'project.pbxproj')).toMatch(/ASSETCATALOG_COMPILER_APPICON_NAME\s*=\s*"?AppIcon"?\s*;/);
  });

  test('TST-002 TC-9.1.1 the name under the app icon reads "Liftbook" on Android and iOS', () => {
    expect([androidManifestLabel(), iosDisplayName()]).toEqual(['Liftbook', 'Liftbook']);
  });

  test('TST-002 TC-9.6.1 the icon in the browser tab is the app icon', () => {
    const favicons = faviconFiles();
    expect(favicons.length).toBeGreaterThan(0);
    const { iconLinks } = indexHtml();
    expect(iconLinks.length).toBeGreaterThan(0);
    // Every icon link of index.html points at a favicon file of the web resources.
    for (const href of iconLinks) {
      const file = href.replace(/^\.?\//, '').split(/[?#]/)[0];
      expect([href, fs.existsSync(repoPath('app', 'src', 'wasmJsMain', 'resources', file))]).toEqual([href, true]);
      expect([href, favicons.some((f) => f.endsWith(`/${file}`))]).toEqual([href, true]);
    }
  });
});

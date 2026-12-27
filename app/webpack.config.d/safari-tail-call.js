// Safari 27.2 (iOS 27.2 and macOS) draws nothing without this: a white page (WebKit bug 329421,
// https://bugs.webkit.org/show_bug.cgi?id=329421; JetBrains CMP-10986). There, a 0 or 1 that JavaScript passes on to WebAssembly in a
// tail call arrives as NaN. Skiko, which draws the app, wraps each of its ~970 functions in exactly such a call:
//     (...a) => (name = loadedWasm._["name"])(...a)
// A call inside `try` is never a tail call, so each wrapper is rewritten to make its call there. `catch` rethrows: the minifier would
// remove an empty `finally`, and a plain `const result = ...; return result`, and make it a tail call again.
//
// Remove this file once no supported Safari has the bug. The build fails when the rewrite no longer matches Skiko's code.
;(function (config) {
    const PLUGIN = 'SafariTailCall';
    const WRAPPER = /\(\.\.\.a\) => (\(([\w$]+) = loadedWasm\._\["\2"\]\)\(\.\.\.a\))/g;
    // A wrapper that still calls in tail position, as written by Skiko or by the minifier.
    const TAIL_CALL = /\(?\.\.\.([\w$]+)\)?\s*=>\s*\([\w$]+\s*=\s*[\w$.]+\._(\.[\w$]+|\["[\w$]+"\])\)\(\.\.\.\1\)/;

    config.plugins.push({
        apply(compiler) {
            const { NormalModule, Compilation, WebpackError } = compiler.webpack;
            compiler.hooks.compilation.tap(PLUGIN, (compilation) => {
                NormalModule.getCompilationHooks(compilation).processResult.tap(PLUGIN, (result, module) => {
                    if (!/[\\/]skiko\.mjs$/.test(module.resource || '')) return result;
                    let count = 0;
                    const source = result[0].toString().replace(WRAPPER, (_, call) => {
                        count += 1;
                        return `(...a) => { try { return ${call} } catch (e) { throw e } }`;
                    });
                    if (count === 0) throw new Error(`${PLUGIN}: no wrapper found in ${module.resource}: has Skiko changed?`);
                    // The source map still fits: every wrapper stays on its own line.
                    return [source, ...result.slice(1)];
                });
                compilation.hooks.processAssets.tap({ name: PLUGIN, stage: Compilation.PROCESS_ASSETS_STAGE_REPORT }, (assets) => {
                    for (const [name, asset] of Object.entries(assets)) {
                        const found = name.endsWith('.js') && asset.source().toString().match(TAIL_CALL);
                        if (found) compilation.errors.push(new WebpackError(`${PLUGIN}: ${name} still has a tail call: ${found[0]}`));
                    }
                });
            });
        },
    });
})(config);

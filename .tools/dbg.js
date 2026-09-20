const v = 24 - 5.42105;
console.log('v (double)        =', v.toPrecision(20));
console.log('fround(v)         =', Math.fround(v).toPrecision(20));
console.log('fround(v)*10000   =', Math.fround(v)*10000);
console.log('round(fround*1e4) =', Math.round(Math.fround(v)*10000));
console.log('=> 4dp            =', Math.round(Math.fround(v)*10000)/10000);
console.log('--- 参照导出是 18.5789 ---');
const f = new Float32Array(1);
f[0] = v; console.log('Float32 实际值     =', f[0].toPrecision(20), '->', Math.round(f[0]*10000)/10000);
// 用截断试试
console.log('截断 4 位          =', Math.trunc(v*10000)/10000);
console.log('toFixed(4)        =', v.toFixed(4));

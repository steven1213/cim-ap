import type { SVGProps } from 'react';

const base: SVGProps<SVGSVGElement> = {
  width: 18,
  height: 18,
  viewBox: '0 0 24 24',
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 1.8,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  'aria-hidden': true,
};

/**
 * CIM MES 品牌图形标——晶圆 + 执行箭头。
 * 圆片是制造对象，穿过其中的箭头表示「主数据发布 → 执行态落地」。
 */
export default function BrandIcon(p: SVGProps<SVGSVGElement>) {
  return (
    <svg {...base} {...p}>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M5 15.5 9.5 11l3 3L19 7.5" />
      <path d="M15.5 7.5H19V11" />
    </svg>
  );
}

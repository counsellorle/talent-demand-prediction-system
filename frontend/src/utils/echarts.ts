import * as echarts from 'echarts/core'
import { BarChart, LineChart } from 'echarts/charts'
import {
  GridComponent,
  TooltipComponent,
  LegendComponent,
  TitleComponent,
  MarkLineComponent,
  MarkPointComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

/**
 * ECharts 按需注册（P2）：原先两个页面 `import * as echarts from 'echarts'` 引入整包，
 * 打包出 1.03MB 的 charts chunk。本项目只用到折线/柱状 + 网格/提示/图例/标线，
 * 按需注册后体积显著下降。新增图表类型时在这里补 use()，不要在页面里引整包。
 */
echarts.use([
  BarChart,
  LineChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  TitleComponent,
  MarkLineComponent,
  MarkPointComponent,
  CanvasRenderer
])

export type { ECharts } from 'echarts/core'
export default echarts

'use strict';
const $ = s => document.querySelector(s);
const state = {user:null,demo:false,csrf:null,page:'home',category:'',canteen:'',query:'',workTab:'reviews',dishes:[],reviews:[],adminDishes:[],detail:null};
const esc = v => String(v ?? '').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const statusName = {PENDING:'待审核',PUBLISHED:'已发布',REJECTED:'已驳回',HIDDEN:'已隐藏',DELETED:'已撤回',OPEN:'处理中',CLOSED:'已处理'};
const roleName = {STUDENT:'同学',MERCHANT:'商户',ADMIN:'管理员',MANAGER:'食堂管理方'};
const date = v => new Date(v).toLocaleString('zh-CN',{month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit'});
const money = v => Number(v).toFixed(2).replace(/\.00$/,'');
let toastTimer, routeVersion=0;
function toast(text,error=false){clearTimeout(toastTimer);$('#toast').textContent=text;$('#toast').className='toast'+(error?' error':'');$('#toast').hidden=false;toastTimer=setTimeout(()=>$('#toast').hidden=true,4500);}
async function refreshCsrf(){state.csrf=await (await fetch('/api/auth/csrf',{credentials:'same-origin'})).json();}
async function api(path,{method='GET',body,headers={}}={}){
  const options={method,credentials:'same-origin',headers:{...headers}};
  if(method!=='GET'){
    if(!state.csrf)await refreshCsrf();
    options.headers[state.csrf.headerName]=state.csrf.token;
    if(body instanceof FormData||body instanceof URLSearchParams)options.body=body;
    else if(body!==undefined){options.headers['Content-Type']='application/json';options.body=JSON.stringify(body);}
  }
  const res=await fetch('/api'+path,options);let data;
  try{data=await res.json();}catch{data={message:'响应格式异常，请重试'};}
  if(!res.ok){if(res.status===401){state.user=null;account();}throw new Error(data.message||'操作失败，请稍后重试');}return data;
}
async function syncUser(){const r=await api('/auth/me');state.user=r.authenticated?r.user:null;account();}
function account(){const u=state.user;$('#account').innerHTML=u?`<div class="account"><span class="avatar">${esc(u.nickname[0])}</span><span>${esc(u.nickname)}</span><button class="text-btn" data-action="logout">退出</button></div>`:`<button class="btn" data-action="login">登录 / 注册 ↗</button>`;$('#work-link').hidden=!u||u.role==='STUDENT';}
function empty(title,subtitle=''){return `<div class="empty"><span>🍃</span>${esc(title)}${subtitle?`<p class="hint">${esc(subtitle)}</p>`:''}</div>`;}
function loginWall(){return `<div class="login-wall">${empty('登录后，继续你的校园美食记录','学生、商户与管理员使用各自的账号登录。')}<p class="actions"><button class="btn" data-action="login">登录账号</button></p></div>`;}
function modal(title,body){$('#modal-content').innerHTML=`<div class="modal-head"><h2>${esc(title)}</h2><button class="close" data-action="close" aria-label="关闭对话框">×</button></div><div class="modal-body">${body}</div>`;if(!$('#modal').open)$('#modal').showModal();}
function close(){if($('#modal').open)$('#modal').close();}
function card(d){return `<button class="dish-card" data-action="dish" data-id="${d.id}"><div class="dish-art"><span class="category">${esc(d.category)}</span><span aria-hidden="true">${esc(d.emoji)}</span></div><div class="dish-info"><h3>${esc(d.name)}</h3><div class="dish-place">${esc(d.canteen)} · ${esc(d.stall)}</div><div class="dish-bottom"><span class="score">★ ${d.avg_score==null?'评价不足':Number(d.avg_score).toFixed(1)}</span><span class="count">${d.review_count} 条评价</span><span class="price"><small>¥</small> ${money(d.price)}</span></div></div></button>`;}
async function render(){
  const version=++routeVersion;state.page=(location.hash.slice(1)||'home').split('?')[0];if(!['home','rank','mine','work'].includes(state.page))state.page='home';
  document.querySelectorAll('[data-nav]').forEach(a=>a.classList.toggle('active',a.dataset.nav===state.page));
  const main=$('#main');main.innerHTML='<div class="loading">正在加载…</div>';
  try{const html=await ({home:homePage,rank:rankPage,mine:minePage,work:workPage}[state.page])();if(version===routeVersion)main.innerHTML=html;}catch(e){if(version===routeVersion)main.innerHTML=`${empty('暂时无法加载',e.message)}<p class="actions"><button class="btn" data-action="refresh">重新加载</button></p>`;}
}
async function homePage(){
 const params=new URLSearchParams({q:state.query,canteen:state.canteen,category:state.category});state.dishes=await api('/dishes?'+params);
 return `<section class="hero"><div class="hero-copy"><span class="eyebrow">GOOD FOOD, GOOD CAMPUS LIFE</span><h1>今天，<br>也要<em>好好吃饭。</em></h1><p>食堂里的宝藏味道，藏在同学们的真实分享里。<br>从这一餐开始，找到你的校园私藏菜单。</p><div class="hero-tags"><span>✦ 细到每一道菜</span><span>✦ 分享真实体验</span><span>✦ 让反馈被看见</span></div></div><div class="hero-art" aria-hidden="true"><div class="plate">🍜</div><div class="floating-note"><strong>吃好每一餐</strong>你的校园美食指南 ↗</div></div></section>
 <section><div class="section-top"><div><h2>发现食堂里的小确幸</h2><p>不用再纠结，今天想吃的就在这里。</p></div><form id="search-form" class="search-box"><span aria-hidden="true">⌕</span><input aria-label="搜索菜品或档口" name="q" placeholder="搜索菜品、档口或口味…" value="${esc(state.query)}"><button type="submit" hidden>搜索</button></form></div>
 <div class="filters">${['','家常菜','盖饭','面食','轻食','早餐'].map(c=>`<button class="filter ${state.category===c?'selected':''}" data-action="category" data-value="${esc(c)}">${c||'全部美味'}</button>`).join('')}<select id="canteen-filter" aria-label="选择食堂">${['','第一食堂','第二食堂','第三食堂'].map(c=>`<option value="${c}" ${state.canteen===c?'selected':''}>${c||'所有食堂'}</option>`).join('')}</select><select id="sort-filter" aria-label="排序"><option value="default">默认排序</option><option value="price">价格从低到高</option><option value="score">评分优先</option></select></div><div id="dish-grid" class="grid">${state.dishes.map(card).join('')}</div>${state.dishes.length?'':empty('还没有找到这道美味','试试其他关键词，或切换食堂与分类。')}<p class="hint">共 ${state.dishes.length} 道菜品 · 评分依据近30天已发布评价，至少5条后显示。新菜品也能被发现。</p></section>`;
}
async function rankPage(){const rows=await api('/rankings');return `<div class="page-title"><span class="eyebrow">CAMPUS FAVORITES</span><h1>校园口碑榜</h1><p>同学们一餐一餐吃出来的推荐。近30天至少5条已发布评价入榜；同分时优先评价数，再按菜品编号排序。</p></div><div class="list">${rows.map((d,i)=>`<button class="rank-row" data-action="dish" data-id="${d.id}"><span class="rank-number">${String(i+1).padStart(2,'0')}</span><span class="rank-emoji">${esc(d.emoji)}</span><span class="rank-copy"><h3>${esc(d.name)}</h3><p>${esc(d.canteen)} · ${esc(d.stall)} · ¥${money(d.price)}</p></span><span class="rank-score">${Number(d.avg_score).toFixed(2)}<small>${d.review_count} 条真实反馈${state.demo?'（演示）':''}</small></span></button>`).join('')||empty('榜单还在积累中','评价达到门槛后，菜品会自动出现在这里。')}</div>`;}
function reviewCard(r,context){
 const own=context==='mine',admin=context==='audit',merchant=context==='merchant';
 return `<article class="review-card"><div class="review-top"><strong>${esc(own||admin||merchant?r.dish_name:r.anon_name||'校园食客')}</strong><span class="score">${'★'.repeat(r.score)}${'☆'.repeat(5-r.score)}</span>${context!=='public'?`<span class="tag ${r.status}">${statusName[r.status]||r.status}</span>`:''}<time>${date(r.created_at)}</time></div><div class="review-context">${esc(r.canteen)} · ${esc(r.stall)} · ${esc(r.meal_period)}</div><p class="review-body">${esc(r.content)}</p>${r.image_key?`<a href="/api/media/${encodeURIComponent(r.image_key)}" target="_blank" rel="noopener"><img class="review-photo" src="/api/media/${encodeURIComponent(r.image_key)}" alt="用户上传的菜品实拍"></a>`:''}${r.reason?`<p class="reason">处理说明：${esc(r.reason)}</p>`:''}${(r.replies||[]).map(rp=>`<div class="reply"><strong>商户回复 · ${date(rp.created_at)}</strong>${esc(rp.content)}</div>`).join('')}<div class="actions">
 ${own&&['PENDING','PUBLISHED','REJECTED'].includes(r.status)?`<button class="btn small light" data-action="edit-review" data-id="${r.id}">修改评价</button><button class="text-btn" data-action="withdraw" data-id="${r.id}">撤回</button>`:''}
 ${admin?`<button class="btn small" data-action="audit" data-id="${r.id}" data-verdict="PUBLISHED">审核通过</button><button class="btn small danger" data-action="audit" data-id="${r.id}" data-verdict="REJECTED">驳回</button>`:''}
 ${merchant?`<button class="btn small light" data-action="reply" data-id="${r.id}">公开回复</button><button class="text-btn" data-action="appeal" data-id="${r.id}">提交申诉</button>`:''}
 ${context==='public'&&state.user?`<button class="text-btn" data-action="report" data-id="${r.id}">举报不当评价</button>`:''}</div></article>`;
}
function ticketCard(t,admin){return `<article class="review-card"><div class="review-top"><strong>${t.kind==='APPEAL'?'商户申诉':'评价举报'} · ${esc(t.dish_name)}</strong><span class="tag">${esc(t.category)}</span><span class="tag ${t.status}">${statusName[t.status]}</span><time>${date(t.created_at)}</time></div><p class="review-body">${esc(t.detail)}</p><div class="reply"><strong>原评价</strong>${esc(t.review_content)}</div>${t.resolution?`<p class="reason">${esc(t.resolution)}</p>`:''}${admin&&t.status==='OPEN'?`<div class="actions"><button class="btn small danger" data-action="resolve" data-id="${t.id}" data-verdict="HIDE">成立，隐藏评价</button>${t.kind==='APPEAL'?`<button class="btn small" data-action="resolve" data-id="${t.id}" data-verdict="RESTORE">成立，恢复评价</button>`:''}<button class="btn small light" data-action="resolve" data-id="${t.id}" data-verdict="DISMISS">不成立，维持原状</button></div>`:''}</article>`;}
async function minePage(){if(!state.user)return loginWall();const [reviews,tickets]=await Promise.all([api('/me/reviews'),api('/me/tickets')]);state.reviews=reviews;return `<div class="page-title"><h1>我的食堂日记</h1><p>记录尝过的味道，也让每一条反馈都有回音。评价提交24小时内可修改或撤回，修改后需要重新审核。</p></div><div class="metrics"><div class="metric"><span>已写评价</span><strong>${reviews.length}</strong></div><div class="metric"><span>已经发布</span><strong>${reviews.filter(r=>r.status==='PUBLISHED').length}</strong></div><div class="metric"><span>等待审核</span><strong>${reviews.filter(r=>r.status==='PENDING').length}</strong></div></div><div class="list">${reviews.map(r=>reviewCard(r,'mine')).join('')||empty('你的第一条美食记录，等你落笔','到发现页选择一道菜，分享就餐感受吧。')}</div><div class="section-top"><h2>我的举报与申诉</h2></div><div class="list">${tickets.map(t=>ticketCard(t,false)).join('')||empty('暂无反馈记录')}</div>`;}
async function workPage(){
 if(!state.user)return loginWall();if(state.user.role==='STUDENT')return empty('这里是商户与管理方工作台');
 const merchant=state.user.role==='MERCHANT',admin=state.user.role==='ADMIN';const tabs=merchant?[['reviews','评价与回复'],['tickets','我的申诉'],['stats','经营统计']]:[['reviews','待审核评价'],['tickets','举报与申诉'],['dishes','菜品管理'],['stats','统计看板'],...(admin?[['logs','操作记录']]:[])];
 if(!tabs.some(t=>t[0]===state.workTab))state.workTab='reviews';
 let html=`<div class="page-title"><span class="eyebrow">WORKSPACE</span><h1>${merchant?'商户工作台':'校园管理台'}</h1><p>${merchant?'认真倾听每一份反馈，回应同学们的期待。':'让评价有序公开，让每一条反馈得到认真处理。'} 当前身份：${roleName[state.user.role]}。</p></div><div class="work-tabs">${tabs.map(t=>`<button class="filter ${state.workTab===t[0]?'selected':''}" data-action="work-tab" data-value="${t[0]}">${t[1]}</button>`).join('')}</div>`;
 if(state.workTab==='reviews'){state.reviews=await api(merchant?'/merchant/reviews':'/admin/reviews');html+=`<div class="list">${state.reviews.map(r=>reviewCard(r,merchant?'merchant':'audit')).join('')||empty(merchant?'还没有可回复的评价':'待审核队列已清空','新评价提交后会出现在这里。')}</div>`;}
 if(state.workTab==='tickets'){const rows=await api(merchant?'/me/tickets':'/admin/tickets');html+=`<div class="list">${rows.map(t=>ticketCard(t,!merchant)).join('')||empty('暂无举报或申诉')}</div>`;}
 if(state.workTab==='stats'){const r=await api('/stats');html+=`<div class="metrics"><div class="metric"><span>近30天已发布评价</span><strong>${r.reviewCount}</strong></div><div class="metric"><span>商户回复率</span><strong>${r.replyRate}%</strong></div><div class="metric"><span>获得评价的菜品</span><strong>${r.rows.length}</strong></div></div><div class="section-top"><p>统计仅包含当前账号授权范围。更新于 ${date(r.updatedAt)}</p><a class="btn small light" href="/api/stats/export">导出 CSV ↓</a></div><div class="table-wrap"><table><thead><tr><th>菜品</th><th>档口</th><th>评价数</th><th>平均分</th><th>已回复</th></tr></thead><tbody>${r.rows.map(d=>`<tr><td>${esc(d.name)}</td><td>${esc(d.stall)}</td><td>${d.review_count}</td><td>${Number(d.avg_score).toFixed(2)}</td><td>${d.replied_count}</td></tr>`).join('')}</tbody></table></div>`;}
 if(state.workTab==='dishes'){state.adminDishes=await api('/admin/dishes');html+=`<div class="section-top"><p>维护菜品信息；下架会保留已有评价记录。</p>${admin?'<button class="btn small" data-action="add-dish">＋ 添加菜品</button>':''}</div><div class="table-wrap"><table><thead><tr><th>菜品</th><th>食堂 / 档口</th><th>价格</th><th>状态</th><th>操作</th></tr></thead><tbody>${state.adminDishes.map(d=>`<tr><td>${esc(d.emoji)} ${esc(d.name)}</td><td>${esc(d.canteen)} / ${esc(d.stall)}</td><td>¥${money(d.price)}</td><td>${d.available?'在售':'已下架'}</td><td><button class="btn small light" data-action="edit-dish" data-id="${d.id}">编辑</button></td></tr>`).join('')}</tbody></table></div>`;}
 if(state.workTab==='logs'){const rows=await api('/admin/logs');html+=`<div class="table-wrap"><table><thead><tr><th>时间</th><th>操作</th><th>对象编号</th><th>说明</th></tr></thead><tbody>${rows.map(x=>`<tr><td>${date(x.created_at)}</td><td>${esc(x.action)}</td><td>${x.object_id}</td><td>${esc(x.detail)}</td></tr>`).join('')}</tbody></table></div>`;}
 return html;
}
function authModal(register=false){modal(register?'创建学生账号':'欢迎回到膳见校园',`<div class="auth-form"><p class="hint">${register?'注册仅创建学生账号，校园身份核验尚未接入。请勿使用真实敏感信息进行演示。':'用一份真实的体验，帮助下一位纠结吃什么的同学。'}</p><form id="auth-form" data-register="${register}"><label>${register?'学号（8～14位数字）':'账号'}<input name="username" required autocomplete="username" ${register?'pattern="[0-9]{8,14}"':''}></label>${register?'<label>昵称<input name="nickname" required minlength="2" maxlength="20" autocomplete="nickname"></label>':''}<label>密码<input name="password" type="password" required ${register?'minlength="8" maxlength="64"':''} autocomplete="${register?'new-password':'current-password'}"></label><p class="form-error" role="alert"></p><button class="btn" type="submit">${register?'创建账号':'登录'}</button></form><p class="actions"><button class="text-btn" data-action="${register?'login':'register'}">${register?'已有账号？去登录':'还没有账号？注册学生账号 →'}</button></p>${state.demo&&!register?`<div class="notice">演示环境可使用以下账号，点击即可填入：<div class="demo-accounts">${[['student','学生'],['merchant','商户'],['admin','管理员'],['manager','食堂管理方']].map(([name,label])=>`<button class="btn small white" data-action="demo-account" data-value="${name}">${label}</button>`).join('')}</div></div>`:''}</div>`);}
function reviewForm(d,r=null){return `<div class="detail-form"><h3>${r?'修改这份就餐体验':'这道菜，合你的口味吗？'}</h3><form id="review-form" data-dish="${d.id}" data-id="${r?.id||''}" data-key="${crypto.randomUUID()}" data-image="${esc(r?.image_key||'')}"><div class="form-row"><label>评分<select name="score">${[5,4,3,2,1].map(n=>`<option value="${n}" ${r?.score===n?'selected':''}>${'★'.repeat(n)} ${n}星</option>`).join('')}</select></label><label>就餐时段<select name="mealPeriod">${['午餐','晚餐','早餐','夜宵'].map(m=>`<option ${r?.meal_period===m?'selected':''}>${m}</option>`).join('')}</select></label></div><label>就餐感受<textarea name="content" required minlength="10" maxlength="1000" placeholder="说说口味、分量、价格或就餐体验（10～500字）">${esc(r?.content||'')}</textarea></label><label>添加一张实拍（可选，JPG / PNG，≤5MiB）<input name="image" type="file" accept="image/jpeg,image/png"></label>${r?.image_key?'<label class="checkbox"><input type="checkbox" name="removeImage">移除原图片</label>':''}<p class="hint">评价匿名展示，由管理员审核后公开。同一菜品每天最多一条有效评价。</p><p class="form-error" role="alert"></p><button class="btn" type="submit">${r?'保存并重新提交审核':'提交评价 →'}</button></form></div>`;}
async function detail(id){const d=await api('/dishes/'+id);state.detail=d;modal('菜品详情',`<div class="detail-hero"><div class="detail-emoji">${esc(d.emoji)}</div><div><h2>${esc(d.name)}</h2><p>${esc(d.canteen)} · ${esc(d.stall)}<br>${esc(d.description)}</p><div class="detail-line"><span class="price"><small>¥</small> ${money(d.price)}</span><span class="score">★ ${d.avg_score==null?'评价不足':Number(d.avg_score).toFixed(2)}</span><span class="hint">${d.review_count} 条近期评价</span></div></div></div>${state.user?.role==='STUDENT'?reviewForm(d):!state.user?'<div class="notice">登录后就能分享你的就餐体验。 <button class="text-btn" data-action="login">去登录 →</button></div>':''}<h3 class="modal-subhead">同学们的就餐体验</h3><div class="list">${d.reviews.map(r=>reviewCard(r,'public')).join('')||empty('还没有公开评价','来分享这道菜的第一份体验吧。')}</div>`);}
function actionForm(type,id,verdict=''){
 const labels={reply:'公开回复',audit:'审核评价',report:'举报评价',appeal:'提交申诉',resolve:'处理举报与申诉',withdraw:'撤回评价'};
 const ticket=['report','appeal'].includes(type);
 modal(labels[type],`<form id="action-form" data-type="${type}" data-id="${id}" data-verdict="${verdict}">${type==='withdraw'?'<p>撤回后评价不再公开，也不会计入评分和榜单。确认撤回这条评价？</p>':`${ticket?`<label>问题类型<select name="category">${(type==='appeal'?['内容失实','恶意攻击','未消费','评分异常','其他']:['内容违规','恶意差评','评分异常','食品安全']).map(v=>`<option>${v}</option>`).join('')}</select></label>`:''}<label>${type==='reply'?'回复内容':type==='audit'||type==='resolve'?'处理理由':'具体说明'}<textarea name="content" required minlength="${type==='appeal'?20:ticket?5:type==='reply'?1:2}" maxlength="${ticket?500:300}" placeholder="请填写清楚具体的说明"></textarea></label>`}<p class="form-error" role="alert"></p><button class="btn" type="submit">确认${type==='audit'?(verdict==='PUBLISHED'?'通过':'驳回'):'提交'}</button></form>`);
}
function dishForm(id){const d=state.adminDishes.find(x=>x.id===id)||{};modal(id?'编辑菜品':'添加菜品',`<form id="dish-form" data-id="${id||''}"><div class="form-row"><label>菜品名称<input name="name" required maxlength="80" value="${esc(d.name||'')}"></label><label>价格（元）<input name="price" type="number" required min="0.01" max="999.99" step="0.01" value="${d.price||''}"></label></div><div class="form-row"><label>食堂编号<input name="canteenId" type="number" min="1" required value="${d.canteen_id||1}"></label><label>食堂名称<input name="canteen" required value="${esc(d.canteen||'第一食堂')}"></label></div><div class="form-row"><label>档口编号<input name="stallId" type="number" min="1" required value="${d.stall_id||1}"></label><label>档口名称<input name="stall" required value="${esc(d.stall||'禾香小炒')}"></label></div><div class="form-row"><label>分类<select name="category">${['家常菜','盖饭','面食','轻食','早餐'].map(c=>`<option ${c===d.category?'selected':''}>${c}</option>`).join('')}</select></label><label>图标（Emoji）<input name="emoji" required value="${esc(d.emoji||'🍲')}"></label></div><label>菜品介绍<textarea name="description" required maxlength="300">${esc(d.description||'')}</textarea></label><label class="checkbox"><input name="available" type="checkbox" ${d.available!==false?'checked':''}>在售</label><p class="form-error" role="alert"></p><button class="btn" type="submit">保存菜品</button></form>`);}
document.addEventListener('click',async e=>{
 const b=e.target.closest('[data-action]');if(!b)return;const {action,id,value,verdict}=b.dataset;
 try{switch(action){
 case 'close':close();break;case 'login':authModal();break;case 'register':authModal(true);break;
 case 'demo-account':{const f=$('#auth-form');f.elements.username.value=value;f.elements.password.value={student:'Student123!',merchant:'Merchant123!',admin:'Admin123!',manager:'Manager123!'}[value];break;}
 case 'logout':await api('/auth/logout',{method:'POST'});await refreshCsrf();await syncUser();close();toast('已退出登录');await render();break;
 case 'dish':await detail(Number(id));break;case 'refresh':await render();break;
 case 'category':state.category=value;await render();break;case 'work-tab':state.workTab=value;await render();break;
 case 'edit-review':{const r=state.reviews.find(x=>x.id===Number(id));modal('修改评价',reviewForm({id:r.dish_id},r));break;}
 case 'reply':case 'audit':case 'report':case 'appeal':case 'resolve':case 'withdraw':actionForm(action,Number(id),verdict);break;
 case 'add-dish':dishForm();break;case 'edit-dish':dishForm(Number(id));break;
 }}catch(err){toast(err.message,true);}
});
document.addEventListener('change',async e=>{if(e.target.id==='canteen-filter'){state.canteen=e.target.value;await render();}if(e.target.id==='sort-filter'){const a=[...state.dishes];if(e.target.value==='price')a.sort((a,b)=>a.price-b.price);if(e.target.value==='score')a.sort((a,b)=>(b.avg_score??-1)-(a.avg_score??-1));$('#dish-grid').innerHTML=a.map(card).join('');}});
document.addEventListener('submit',async e=>{
 const form=e.target;if(!['auth-form','search-form','review-form','action-form','dish-form'].includes(form.id))return;e.preventDefault();
 const data=new FormData(form),body=Object.fromEntries(data);const button=form.querySelector('button[type=submit]'),error=form.querySelector('.form-error');if(button)button.disabled=true;if(error)error.textContent='';
 try{
  if(form.id==='search-form'){state.query=body.q;await render();return;}
  if(form.id==='auth-form'){
   if(form.dataset.register==='true'){await api('/auth/register',{method:'POST',body});toast('账号已创建，请登录');authModal();return;}
   await api('/auth/login',{method:'POST',body:new URLSearchParams({username:body.username,password:body.password})});await refreshCsrf();await syncUser();close();toast('欢迎回来，'+state.user.nickname);await render();
  }
  if(form.id==='review-form'){
   const content=body.content.trim();if([...content].length<10||[...content].length>500)throw new Error('评价正文需为10～500字');
   let imageKey=body.removeImage?null:(form.dataset.image||null);const file=form.elements.image.files[0];
   if(file){if(file.size>5*1024*1024)throw new Error('图片不能超过5MiB');const upload=new FormData();upload.append('file',file);imageKey=(await api('/media',{method:'POST',body:upload})).key;form.dataset.image=imageKey;}
   const draft={dishId:Number(form.dataset.dish),score:Number(body.score),content,mealPeriod:body.mealPeriod,imageKey};
   await api('/reviews'+(form.dataset.id?'/'+form.dataset.id:''),{method:form.dataset.id?'PATCH':'POST',body:draft,headers:{'Idempotency-Key':form.dataset.key}});close();toast('评价已提交，等待管理员审核');location.hash='mine';await render();
  }
  if(form.id==='action-form'){
   const {type,id,verdict}=form.dataset;let path,method='POST',payload;
   if(type==='withdraw'){path='/reviews/'+id;method='DELETE';}
   if(type==='reply'){path='/merchant/reviews/'+id+'/reply';payload={content:body.content};}
   if(type==='audit'){path='/admin/reviews/'+id+'/audit';payload={verdict,reason:body.content};}
   if(type==='resolve'){path='/admin/tickets/'+id+'/resolve';payload={verdict,reason:body.content};}
   if(type==='report'||type==='appeal'){path='/tickets';payload={reviewId:Number(id),kind:type==='report'?'REPORT':'APPEAL',category:body.category,detail:body.content};}
   await api(path,{method,body:payload});close();toast('操作已完成');await render();
  }
  if(form.id==='dish-form'){const b={...body,canteenId:Number(body.canteenId),stallId:Number(body.stallId),price:Number(body.price),available:body.available==='on'};await api('/admin/dishes'+(form.dataset.id?'/'+form.dataset.id:''),{method:form.dataset.id?'PUT':'POST',body:b});close();toast('菜品已保存');await render();}
 }catch(err){if(error)error.textContent=err.message;else toast(err.message,true);}finally{if(button&&button.isConnected)button.disabled=false;}
});
window.addEventListener('hashchange',()=>{close();render();});
$('#modal').addEventListener('click',e=>{if(e.target===$('#modal')){const r=$('#modal').getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)close();}});
(async()=>{try{await refreshCsrf();const c=await api('/config');state.demo=c.demo;$('#demo-banner').hidden=!c.demo;await syncUser();await render();}catch(e){$('#main').innerHTML=empty('连接服务失败',e.message);}})();

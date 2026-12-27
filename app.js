/* ==========================================
   KeyDhan™ V20.1 Enterprise
========================================== */

/* ---------- MENU ---------- */

const menuBtn=document.getElementById("menuBtn");
const menu=document.getElementById("menu");
if(menuBtn&&menu){
 let backdrop=document.querySelector(".mobile-menu-backdrop");
 if(!backdrop){backdrop=document.createElement("div");backdrop.className="mobile-menu-backdrop";backdrop.setAttribute("aria-hidden","true");document.body.appendChild(backdrop);}
 const closeMenu=()=>{menu.classList.remove("show");backdrop.classList.remove("show");menuBtn.setAttribute("aria-expanded","false");menuBtn.setAttribute("aria-label","Open navigation menu");document.body.classList.remove("menu-open");};
 const openMenu=()=>{menu.classList.add("show");backdrop.classList.add("show");menuBtn.setAttribute("aria-expanded","true");menuBtn.setAttribute("aria-label","Close navigation menu");document.body.classList.add("menu-open");};
 menuBtn.addEventListener("click",e=>{e.preventDefault();e.stopPropagation();menu.classList.contains("show")?closeMenu():openMenu();});
 backdrop.addEventListener("click",closeMenu);
 menu.addEventListener("click",e=>{if(e.target.closest("a"))closeMenu();});
 document.addEventListener("keydown",e=>{if(e.key==="Escape")closeMenu();});
 document.addEventListener("click",e=>{if(menu.classList.contains("show")&&!menu.contains(e.target)&&!menuBtn.contains(e.target))closeMenu();});
 window.addEventListener("resize",()=>{if(window.innerWidth>768)closeMenu();});
}

/* ---------- HIDDEN ADMIN ---------- */

let adminTap=0;
let adminTimer;

const adminLogo=document.getElementById("adminLogo");

if(adminLogo){

adminLogo.addEventListener("click",()=>{

adminTap++;

clearTimeout(adminTimer);

adminTimer=setTimeout(()=>{

adminTap=0;

},2000);

if(adminTap>=5){

window.location.href="/admin/";

}

});

}

/* ---------- FORMAT ---------- */

function money(v){

return "₹"+Number(v).toLocaleString("en-IN",{

maximumFractionDigits:2

});

}

/* ---------- INDIAN LOAN AMOUNT FORMATTING ---------- */
const loanAmountField=document.getElementById("loan");
function formatIndianAmount(value){
  const digits=String(value??"").replace(/\D/g,"");
  return digits ? Number(digits).toLocaleString("en-IN",{maximumFractionDigits:0,useGrouping:true}) : "";
}
if(loanAmountField){
  loanAmountField.addEventListener("input",()=>{
    const field=loanAmountField;
    const cursor=field.selectionStart??field.value.length;
    const digitsBeforeCursor=field.value.slice(0,cursor).replace(/\D/g,"").length;
    const digits=field.value.replace(/\D/g,"");
    const formatted=formatIndianAmount(digits);
    field.value=formatted;
    let nextCursor=0,seen=0;
    while(nextCursor<formatted.length&&seen<digitsBeforeCursor){
      if(/\d/.test(formatted[nextCursor]))seen++;
      nextCursor++;
    }
    field.setSelectionRange(nextCursor,nextCursor);
  });
}

/* ---------- LOCAL DATE DEFAULT ---------- */
function getLocalToday(){
  const now=new Date();
  return now.getFullYear()+"-"+String(now.getMonth()+1).padStart(2,"0")+"-"+String(now.getDate()).padStart(2,"0");
}

/* ---------- EMI FIELD LABELS ---------- */
const tenureUnitField=document.getElementById("type");
const tenureLabelField=document.getElementById("tenureLabel");
function syncTenureLabel(){
  if(tenureLabelField&&tenureUnitField){
    tenureLabelField.textContent="Tenure";
  }
}
if(tenureUnitField)tenureUnitField.addEventListener("change",syncTenureLabel);
syncTenureLabel();

/* ---------- EMI ---------- */

let chart=null;
let chartLibraryPromise=null;

function loadChartLibrary(){
  if(window.Chart) return Promise.resolve(window.Chart);
  if(!chartLibraryPromise){
    chartLibraryPromise=new Promise((resolve,reject)=>{
      const script=document.createElement("script");
      script.src="https://cdn.jsdelivr.net/npm/chart.js@4.4.7/dist/chart.umd.min.js";
      script.async=true;
      script.onload=()=>window.Chart?resolve(window.Chart):reject(new Error("Chart.js did not initialise"));
      script.onerror=()=>reject(new Error("Chart.js could not be loaded"));
      document.head.appendChild(script);
    });
  }
  return chartLibraryPromise;
}

function calc(){

const loan=document.getElementById("loan");
const rate=document.getElementById("rate");
const tenure=document.getElementById("tenure");
const type=document.getElementById("type");

let P=Number(String(loan.value).replace(/,/g,""));
let R=Number(rate.value);
let N=Number(tenure.value);

if(type.value==="y") N*=12;

if(!P||!R||!N){

alert("Please fill all fields.");

return;

}

const r=R/1200;
// The disbursement date is automatic and uses the user's current local date.
const disbursement=new Date(getLocalToday()+"T00:00:00");

const EMI=P*r*Math.pow(1+r,N)/(Math.pow(1+r,N)-1);
const total=EMI*N;
const interest=total-P;
const flatYear=((interest/P)/(N/12))*100;
const flatMonth=flatYear/12;

// KeyDhan bank rule: disbursement on/before the 5th has no Pre-EMI;
// after the 5th, charge interest until the next month's 5th on a 30-day basis.
let preEmiDays=0;
let firstEmiDate;
if(disbursement.getDate()<=5){
  firstEmiDate=new Date(disbursement.getFullYear(),disbursement.getMonth()+1,5);
}else{
  const cutoffDate=new Date(disbursement.getFullYear(),disbursement.getMonth()+1,5);
  preEmiDays=Math.max(0,Math.round((Date.UTC(cutoffDate.getFullYear(),cutoffDate.getMonth(),cutoffDate.getDate())-Date.UTC(disbursement.getFullYear(),disbursement.getMonth(),disbursement.getDate()))/86400000));
  firstEmiDate=new Date(disbursement.getFullYear(),disbursement.getMonth()+2,5);
}
const preEmiAmount=P*(R/1200)*(preEmiDays/30);
const formatDate=d=>d.toLocaleDateString("en-IN",{day:"2-digit",month:"short",year:"numeric"});

emi.innerText=money(EMI);
interestEl.innerText=money(interest);
totalEl.innerText=money(total);
flatM.innerText=flatMonth.toFixed(2)+"%";
flatY.innerText=flatYear.toFixed(2)+"%";
const preEmiValue=document.getElementById("preEmi");
const preEmiDaysValue=document.getElementById("preEmiDays");
const emiDateValue=document.getElementById("emiDate");
if(preEmiValue) preEmiValue.textContent=money(preEmiAmount);
if(preEmiDaysValue) preEmiDaysValue.textContent=preEmiDays===0?"No Pre-EMI (0 days)":preEmiDays+" day"+(preEmiDays===1?"":"s")+" · 30-day basis";
if(emiDateValue) emiDateValue.textContent=formatDate(firstEmiDate);

results.style.display="block";
chartBox.style.display="none";

createAmortisation(P,r,EMI,N);
drawPie(P,interest);

}

window.resetEMI = function resetEMI(){
  ["loan","rate","tenure"].forEach(id=>{
    const field=document.getElementById(id);
    if(field)field.value="";
  });
  const type=document.getElementById("type");
  if(type)type.value="m";
  const resultPanel=document.getElementById("results");
  const schedule=document.getElementById("chart");
  if(resultPanel)resultPanel.style.display="none";
  if(schedule)schedule.style.display="none";
  const rows=document.getElementById("rows");
  if(rows)rows.innerHTML="";
  if(typeof chart!=="undefined"&&chart){chart.destroy();chart=null;}
}

/* ---------- ELEMENT SHORTCUTS ---------- */

const results=document.getElementById("results");
const chartBox=document.getElementById("chart");
const emi=document.getElementById("emi");
const interestEl=document.getElementById("interest");
const totalEl=document.getElementById("total");
const flatM=document.getElementById("flatM");
const flatY=document.getElementById("flatY");

/* ---------- AMORTISATION ---------- */

function createAmortisation(P,r,EMI,N){

const rows=document.getElementById("rows");

rows.innerHTML="";

let bal=P;

for(let i=1;i<=Math.min(N,240);i++){

const ip=bal*r;
const pp=EMI-ip;

bal=Math.max(0,bal-pp);

rows.innerHTML+=`
<tr>
<td>${i}</td>
<td>${money(pp)}</td>
<td>${money(ip)}</td>
<td>${money(bal)}</td>
</tr>`;

}

}

/* ---------- TOGGLE ---------- */

function toggleChart(){

chartBox.style.display=
chartBox.style.display==="block"
?"none":"block";

}

/* ---------- PIE CHART ---------- */

async function drawPie(principal,interest){

const canvas=document.getElementById("emiChart");

if(!canvas) return;

try{
const ChartLibrary=await loadChartLibrary();
const ctx=canvas.getContext("2d");
if(chart) chart.destroy();
chart=new ChartLibrary(ctx,{
type:"pie",
data:{
labels:["Principal","Interest"],
datasets:[{
data:[principal,interest],
backgroundColor:["#D4AF37","#4B5563"]
}]
},
options:{
responsive:true,
maintainAspectRatio:false,
layout:{padding:4},
plugins:{
legend:{
position:"bottom",
labels:{
color:"#fff",
boxWidth:16,
boxHeight:12,
padding:12,
font:{size:12}
}
}
}
}
});

}catch(error){console.warn("EMI chart is unavailable; calculation results remain available.",error);}
}

/* ---------- PROPERTY AUTO FILL ---------- */

function enquire(property,amount,propertyId,location){
const params=new URLSearchParams({property:property||"",price:amount||"",propertyId:propertyId||"",location:location||""});
window.location.href="/property-enquiry.html?"+params.toString();
}

/* ---------- ENTER KEY ---------- */

["loan","rate","tenure"].forEach(id=>{

const field=document.getElementById(id);

if(field){

field.addEventListener("keypress",e=>{

if(e.key==="Enter") calc();

});

}

});

/* ---------- LEAD FORM API ---------- */

const enquiryTypeField=document.getElementById("loanType");
const propertyNameField=document.getElementById("propertyName");
const budgetField=document.getElementById("budget");
function syncEnquiryFields(){
  if(!enquiryTypeField)return;
  const selectedType=enquiryTypeField.value.trim().toLowerCase().replace(/\\s+/g," ");
  const isRealEstate=selectedType==="real estate";
  const loanAmountTypes=["home loan","business loan","loan against property","balance transfer"];
  const showLoanAmount=loanAmountTypes.includes(selectedType);
  if(propertyNameField){
    propertyNameField.hidden=!isRealEstate;
    propertyNameField.disabled=!isRealEstate;
    if(!isRealEstate)propertyNameField.value="";
  }
  if(budgetField){
    budgetField.hidden=!showLoanAmount;
    budgetField.disabled=!showLoanAmount;
    budgetField.required=false;
    if(!showLoanAmount)budgetField.value="";
  }
}
if(enquiryTypeField){
  enquiryTypeField.addEventListener("change",syncEnquiryFields);
  syncEnquiryFields();
}

const form=document.getElementById("leadForm");

// Load the Admin WhatsApp destination while the visitor is filling the form.
const keydhanWhatsAppSettingsPromise=fetch("https://admin-api.keydhan.com/api/settings",{cache:"no-store"})
  .then(r=>r.ok?r.json():{})
  .catch(()=>({}));

if(form){

// A shared form-level lock also protects against duplicate submit handlers.
form.addEventListener("input",function(){
  if(form.dataset.keydhanSubmitted==="true"){
    form.dataset.keydhanSubmitted="false";
    const button=form.querySelector('button[type="submit"]');
    if(button){button.disabled=false;button.textContent="Submit Enquiry ↗";}
    document.querySelectorAll("#keydhanWhatsAppNotice").forEach(node=>node.remove());
  }
});

form.addEventListener("submit",async function(e){

e.preventDefault();
if(form.dataset.keydhanSubmitting==="true"||form.dataset.keydhanSubmitted==="true")return;

const mobileField=document.getElementById("mobile");
const emailField=document.getElementById("email");
const requirementField=document.getElementById("message");
const privacyConsent=document.getElementById("privacyConsent");
if(privacyConsent&&!privacyConsent.checked){privacyConsent.setCustomValidity("Please read and acknowledge the Privacy Policy and Terms & Conditions.");privacyConsent.reportValidity();privacyConsent.focus();return;}
if(privacyConsent)privacyConsent.setCustomValidity("");
const mobileError=document.getElementById("mobileError");
const mobileValue=mobileField.value.replace(/\s+/g,"");
const emailValue=emailField.value.trim();
const validIndianMobile=/^[6-9]\d{9}$/.test(mobileValue);
const validEmail=!emailValue||/^[A-Za-z0-9.!#$%&'*+\/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+$/.test(emailValue);

mobileField.setCustomValidity("");
emailField.setCustomValidity("");
mobileError.hidden=validIndianMobile;
mobileField.setAttribute("aria-invalid",String(!validIndianMobile));
if(!validIndianMobile){
  mobileError.textContent="Please enter a valid mobile number.";
  mobileField.focus();
  return;
}
if(!validEmail){
  emailField.setCustomValidity("Please enter a valid email address.");
  emailField.reportValidity();
  return;
}
mobileField.value=mobileValue;
emailField.value=emailValue;

const requirementValue=requirementField.value.trim();
requirementField.setCustomValidity("");
if(requirementValue.length<10){
  requirementField.setCustomValidity("Please describe your requirement in at least 10 characters.");
  requirementField.reportValidity();
  requirementField.focus();
  return;
}
requirementField.value=requirementValue;

const submitButton=form.querySelector('button[type="submit"]');
form.dataset.keydhanSubmitting="true";
if(submitButton){submitButton.disabled=true;submitButton.textContent="Submitting…";}

const data={

name:document.getElementById("name").value,
mobile:document.getElementById("mobile").value,
email:document.getElementById("email").value,
interest:document.getElementById("loanType").value,
amount:document.getElementById("budget").value,
propertyId:document.getElementById("propertyName")?.value||"",
city:document.getElementById("city").value,
message:document.getElementById("message").value

};

try{

const res=await fetch("https://admin-api.keydhan.com/api/leads",{

method:"POST",

headers:{
"Content-Type":"application/json"
},

body:JSON.stringify(data)

});

const out=await res.json();

if(out.success){

showToast("Thank you! Your enquiry has been received.");
form.dataset.keydhanSubmitted="true";
form.reset();
if(submitButton){submitButton.disabled=true;submitButton.textContent="Enquiry Submitted ✓";}
syncEnquiryFields();

// Normal WhatsApp cannot send silently. Offer a user-clicked, pre-filled
// notification to the business number configured in Admin > Settings.
document.querySelectorAll("#keydhanWhatsAppNotice").forEach(node=>node.remove());
try{
  const settingsData=await keydhanWhatsAppSettingsPromise;
  const rawNumber=String(settingsData.settings?.whatsapp||"").replace(/\D/g,"");
  if(rawNumber.length>=10){
    const message=[
      "New Enquiry - KeyDhan™",
      "Name: "+data.name,
      "Mobile: "+data.mobile,
      "Email: "+(data.email||"Not provided"),
      "Enquiry Type: "+data.interest,
      "Budget: "+(data.amount||"Not provided"),
      "Property: "+(data.propertyId||"Not provided"),
      "City: "+(data.city||"Not provided"),
      "Message: "+(data.message||"Not provided")
    ].join("\n");
    const notice=document.createElement("div");
    notice.id="keydhanWhatsAppNotice";
    notice.style.cssText="margin-top:14px;padding:14px;border:1px solid rgba(212,175,55,.45);border-radius:12px;background:rgba(212,175,55,.08);text-align:center";
    const copy=document.createElement("p");
    copy.textContent="Thank you for your enquiry! Our team will get in touch with you shortly.";
    copy.style.cssText="margin:0 0 10px;color:inherit;font-size:14px";
    const link=document.createElement("a");
    link.href="https://wa.me/"+rawNumber+"?text="+encodeURIComponent(message);
    link.target="_blank";
    link.rel="noopener noreferrer";
    link.textContent="Continue on WhatsApp";
    link.style.cssText="display:inline-flex;align-items:center;justify-content:center;padding:12px 18px;border-radius:9px;background:#25D366;color:#062b16;font-weight:700;text-decoration:none";
    notice.append(copy,link);
    form.insertAdjacentElement("afterend",notice);
  }else{
    showToast("Thank you! Your enquiry has been received. Our team will contact you shortly.");
  }
}catch(settingsError){
  console.warn("WhatsApp notification link unavailable",settingsError);
}

}else{
form.dataset.keydhanSubmitted="false";
if(submitButton){submitButton.disabled=false;submitButton.textContent="Submit Enquiry ↗";}
showToast("Submission failed.");

}

}catch(err){
form.dataset.keydhanSubmitted="false";
if(submitButton){submitButton.disabled=false;submitButton.textContent="Submit Enquiry ↗";}
showToast("Server unavailable.");

}

finally{
  form.dataset.keydhanSubmitting="false";
  if(form.dataset.keydhanSubmitted!=="true"&&submitButton)submitButton.disabled=false;
}

});

}

/* ---------- TOAST ---------- */

function showToast(msg){

const old=document.getElementById("toast");

if(old) old.remove();

const div=document.createElement("div");

div.id="toast";

div.innerText=msg;

div.style.cssText=`
position:fixed;
bottom:20px;
right:20px;
background:#D4AF37;
color:#111;
padding:14px 20px;
border-radius:12px;
font-weight:700;
box-shadow:0 10px 30px rgba(0,0,0,.35);
z-index:9999;
`;

document.body.appendChild(div);

setTimeout(()=>{

div.remove();

},2500);

}

/* ---------- APP INFO ---------- */

const KeyDhan={

version:"V20.1",

security:"Cloudflare Access Ready",

status:"Production Ready"

};

console.log("KeyDhan™ V20.1 Loaded");


/* ---------- LIVE CMS CONTENT + PROPERTIES ---------- */
(async function loadKeyDhanCMS(){
 const API_URL="https://admin-api.keydhan.com/api";
 const safe=s=>String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
 try{
  const [cr,pr,sr,or]=await Promise.all([fetch(API_URL+"/content",{cache:"no-store"}),fetch(API_URL+"/properties",{cache:"no-store"}),fetch(API_URL+"/settings",{cache:"no-store"}),fetch(API_URL+"/loan-offers",{cache:"no-store"})]);
  const cd=cr.ok?await cr.json():{},pd=pr.ok?await pr.json():{},sd=sr.ok?await sr.json():{},od=or.ok?await or.json():{};
  const c=cd.content||{};const s=sd.settings||{};
  const optimizeCloudinaryImage=(raw,width=1600)=>{try{const u=new URL(String(raw||""),location.href);if(u.hostname!=="res.cloudinary.com"||!u.pathname.includes("/image/upload/"))return String(raw||"");const marker="/image/upload/";const parts=(u.pathname.split(marker)[1]||"").split("/");if(parts[0]&&/(?:^|,)(?:f_auto|q_auto|w_\\d+|c_limit)(?:,|$)/.test(parts[0]))parts.shift();u.pathname=u.pathname.split(marker)[0]+marker+"f_auto,q_auto,w_"+Math.max(320,Math.min(2000,Number(width)||1600))+",c_limit/"+parts.join("/");return u.href;}catch(_){return String(raw||"");}};
  const set=(selector,value)=>{const el=document.querySelector(selector);if(el&&value)el.textContent=value};
  set(".hero h1",c.heroTitle);set(".hero p",c.heroSubtitle);set(".hero .btn",c.heroButton);set("#services h2",c.servicesTitle);set("#properties h2",c.propertiesTitle);set("#contact h2",c.contactTitle);
  if(c.heroImage){const hero=document.querySelector(".hero");if(hero){const heroImage=optimizeCloudinaryImage(c.heroImage,1600);hero.style.backgroundImage="linear-gradient(90deg,rgba(2,8,20,.88),rgba(2,8,20,.55)),url("+JSON.stringify(heroImage)+")";}}
  const services=document.querySelector("#services .grid");if(services&&Array.isArray(c.services)&&c.services.length)services.innerHTML=c.services.map(x=>'<div class="card">'+safe(x)+'</div>').join("");
  const grid=document.querySelector("#properties .grid");const props=Array.isArray(pd.properties)?pd.properties:[];
  const priceLabel=v=>{const raw=String(v??"").trim();if(!raw)return "Price on request";if(/[₹]|lakh|lac|crore|cr\\b|\\bnegotiable\\b/i.test(raw))return raw;const n=Number(raw.replace(/[,\\s]/g,""));if(!Number.isFinite(n)||n<=0)return raw;if(n>=10000000)return "₹"+(n/10000000).toLocaleString("en-IN",{maximumFractionDigits:2})+" Crore";if(n>=100000)return "₹"+(n/100000).toLocaleString("en-IN",{maximumFractionDigits:2})+" Lakh";return "₹"+n.toLocaleString("en-IN")};
  const optimizePropertyImage=(raw,width=800)=>optimizeCloudinaryImage(raw,width);
  const homeCard=p=>{
   const title=safe(p.title||"Property"),image=String(p.image||"").trim(),location=safe(!image&&String(p.location||"").trim().toLowerCase()==="advitya homes"?"Advitya Central":p.location||"Location on request"),description=safe(p.description||p.desc||"");
   const beds=Number(p.bedrooms)||0,type=safe(p.type||p.propertyType||p.property_type||"Residential");
   const visual=image?'<div class="home-property-visual"><span class="visual-brand">KEYDHAN PROPERTY</span><img loading="lazy" decoding="async" fetchpriority="low" width="600" height="400" src="'+safe(optimizePropertyImage(image,600))+'" alt="'+title+'" onerror="this.remove()"></div>':'<div class="home-property-visual home-property-placeholder"><span class="visual-brand">KEYDHAN PROPERTY</span><svg class="home-house-icon" viewBox="0 0 64 64" fill="none" aria-hidden="true"><path d="M8 29 32 9l24 20M15 25v29h34V25M26 54V37h12v17" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg></div>';
   const price=safe(priceLabel(p.price));
   const detailSlug=String(p.slug||p.title||"property").toLowerCase().replace(/[^a-z0-9]+/g,"-").replace(/^-|-$/g,"");
   const detailHref=String(p.detailUrl||p.url||p.href||("/property/"+encodeURIComponent(detailSlug)+"/"));
   const pin='<svg viewBox="0 0 24 24" width="16" height="16" fill="none" aria-hidden="true"><path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z" stroke="currentColor" stroke-width="1.8"/><circle cx="12" cy="10" r="2.5" stroke="currentColor" stroke-width="1.8"/></svg>';
   return '<article class="card home-property-card">'+visual+'<div class="home-property-body"><h3 class="home-property-title"><a href="'+detailHref+'">'+title+'</a></h3><div class="home-property-price">'+price+'</div><div class="home-property-location">'+pin+'<span>'+location+'</span></div><div class="home-property-tags">'+(p.configuration?'<span class="home-property-detail">'+safe(p.configuration)+'</span>':(beds?'<span class="home-property-detail">'+beds+' BHK</span>':''))+(type?'<span class="home-property-detail">'+type+'</span>':'')+(p.featured?'<span class="home-property-badge">★ Featured</span>':'')+'</div>'+(description?'<p class="home-property-description">'+description+'</p>':'')+'<div class="home-property-actions"><a class="home-property-details-link" href="'+detailHref+'">View Details <span aria-hidden="true">→</span></a><button type="button" class="home-property-enquire" data-enquire-title="'+title+'" data-enquire-price="'+safe(p.price)+'" data-enquire-id="'+safe(p.id||"")+'" data-enquire-location="'+location+'">Enquire Now <span aria-hidden="true">↗</span></button></div></div></article>';
  }
  if(grid){
   const status=document.getElementById("featuredStatus"),prev=document.getElementById("featuredPrev"),next=document.getElementById("featuredNext"),dots=document.getElementById("featuredDots");
   const dateValue=p=>{for(const k of ["updatedAt","updated_at","lastUpdated","last_updated","modifiedAt","modified_at","publishedAt","published_at","createdAt","created_at","timestamp"]){const v=p&&p[k];if(v){const n=typeof v==="number"?(v<1e12?v*1000:v):Date.parse(v);if(Number.isFinite(n))return n;}}return 0;};
   const manualProperties=[{id:"keydhan-gadpuri-featured",title:"Gadpuri Toll Residential Project",slug:"gadpuri-toll-residential-project",detailUrl:"/properties/gadpuri-toll-residential-project/",image:"/properties/gadpuri-toll-residential-project/assets/gadpuri-project-banner.webp",location:"Main Mathura Road, Gadpuri Toll Tax, Faridabad",price:"₹74 Lakh onwards",type:"Residential",configuration:"2 & 3 BHK",bedrooms:0,featured:true,status:"published",description:"Premium 2 & 3 BHK residences on Main Mathura Road, near Gadpuri Toll Tax, Faridabad."}];
   const isGadpuri=p=>String(p.slug||"").toLowerCase()==="gadpuri-toll-residential-project"||String(p.title||"").toLowerCase().includes("gadpuri toll residential");
   const published=props.filter(p=>String(p.status||"published").toLowerCase()==="published");
   const combined=[...manualProperties.filter(m=>!published.some(isGadpuri)),...published];
   const slides=combined.filter(p=>String(p.image||"").trim()).sort((a,b)=>dateValue(b)-dateValue(a)).slice(0,6).map(p=>String(p.title||"").toLowerCase().includes("advitya height")?{...p,price:"₹65 Lakh"}:p);let current=0;
   const render=()=>{grid.innerHTML=slides.length?homeCard(slides[current]):"<p>No properties available right now.</p>";if(status)status.textContent=slides.length?"Showing property "+(current+1)+" of "+slides.length+" · "+slides.length+" published":"No published properties yet";if(prev)prev.disabled=slides.length<2;if(next)next.disabled=slides.length<2;if(dots)dots.innerHTML=slides.map((p,i)=>'<button type="button" class="slider-dot'+(i===current?" active":"")+'" data-slide="'+i+'" aria-label="Show property '+(i+1)+'"></button>').join("");};
   const goTo=i=>{if(slides.length<2)return;current=(i+slides.length)%slides.length;render();};
   render();if(prev)prev.addEventListener("click",()=>goTo(current-1));if(next)next.addEventListener("click",()=>goTo(current+1));if(dots)dots.addEventListener("click",e=>{const b=e.target.closest("[data-slide]");if(b)goTo(Number(b.dataset.slide)||0);});
   let startX=0;let autoTimer=window.setInterval(()=>{if(!document.hidden&&slides.length>1)goTo(current+1);},4500);
   const restartAuto=()=>{window.clearInterval(autoTimer);autoTimer=window.setInterval(()=>{if(!document.hidden&&slides.length>1)goTo(current+1);},7000);};
   grid.addEventListener("touchstart",e=>{startX=e.changedTouches[0].clientX;restartAuto();},{passive:true});grid.addEventListener("touchend",e=>{const dx=e.changedTouches[0].clientX-startX;if(Math.abs(dx)>35)goTo(current+(dx<0?1:-1));},{passive:true});
   [prev,next,dots].forEach(el=>{if(el)el.addEventListener("click",restartAuto);});
   grid.addEventListener("click",e=>{const b=e.target.closest("[data-enquire-title]");if(b)enquire(b.dataset.enquireTitle,b.dataset.enquirePrice,b.dataset.enquireId,b.dataset.enquireLocation);});
  }
  const offerGrid=document.querySelector("#offers .grid");const offers=Array.isArray(od.offers)?od.offers:[];if(offerGrid)offerGrid.innerHTML=offers.map(o=>'<div class="card"><h3>'+safe(o.title)+'</h3><p>'+safe(o.lender)+'</p><p>'+safe(o.interestRate)+'</p><p>'+safe(o.description)+'</p></div>').join("");
  if(s.contactEmail){const emailLink=document.querySelector("footer .footer-email a");const emailText=emailLink&&emailLink.querySelector("span");if(emailLink&&emailText){emailText.textContent=s.contactEmail;emailLink.href="mailto:"+s.contactEmail;}}
 }catch(e){console.warn("KeyDhan CMS content not loaded; static page fallback remains.",e)}
})();
